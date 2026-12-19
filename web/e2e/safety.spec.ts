import { expect, test } from '@playwright/test'
import {
  REQUESTS, as, budgets, createAndRun, events, expectScriptedAgent, ordersFor, payload, runs, waitForStatus,
} from './helpers.ts'

// Regression tests for the money-safety rails: a finished request never buys again, and the payment rail
// refuses cards and charges that policy has not allowed. These go straight at the API, like the README's curl.

const API = '/api/v1'

test('a reply or a repeated run on a finished request does not restart the agent or pay again', async ({
  request,
}) => {
  const id = await createAndRun(request, 'arjun', REQUESTS.monitors)
  await expectScriptedAgent(request, id)
  await waitForStatus(request, id, /ORDER_PLACED|DELIVERED/)

  const runsBefore = (await runs(request, id)).length
  const ordersBefore = await ordersFor(request, id)
  expect(ordersBefore.filter((o) => o.poNumber)).toHaveLength(1)

  const reply = await request.post(`${API}/requests/${id}/messages`, {
    headers: as('arjun'),
    data: { text: 'Actually, make it 30.' },
  })
  expect(reply.ok()).toBeTruthy()
  expect((await request.post(`${API}/requests/${id}/run`, { headers: as('arjun') })).status()).toBe(202)

  // The repeated run is refused and says why in the decision log.
  await expect
    .poll(async () => (await events(request, id)).find((e) => e.type === 'AGENT_NOT_STARTED')?.summary)
    .toContain('already')

  expect((await runs(request, id)).length).toBe(runsBefore)
  expect(await ordersFor(request, id)).toHaveLength(ordersBefore.length)
  expect((await events(request, id)).filter((e) => e.type === 'PAYMENT_CAPTURED')).toHaveLength(1)
})

test('the payment rail refuses a second card for a paid order and declines a reused card', async ({ request }) => {
  const id = await createAndRun(request, 'arjun', REQUESTS.monitors)
  await expectScriptedAgent(request, id)
  await waitForStatus(request, id, /ORDER_PLACED|DELIVERED/)
  const paid = (await ordersFor(request, id)).find((o) => o.poNumber)!

  const eng = async () => (await budgets(request)).filter((b) => b.costCenter === 'ENG').map((b) => b.reservedPaise)
  const reservedBefore = await eng()

  // A second card for the same order would mean a second reservation and a second payment.
  const card = await request.post(`${API}/payments/cards`, { headers: as('kavya'), data: { orderId: paid.id, capPaise: 100 } })
  expect(card.status()).toBe(422)
  expect((await card.json()).error).toContain('already paid')
  expect(await eng()).toEqual(reservedBefore)

  // The single-use card that paid it cannot be charged again, whatever idempotency key is used.
  const issued = (await events(request, id)).find((e) => e.type === 'CARD_ISSUED')!
  const charge = await request.post(`${API}/payments/charges`, {
    headers: { ...as('kavya'), 'Idempotency-Key': `e2e-reuse-${id}-${Date.now()}` },
    data: { cardId: payload<{ cardId: number }>(issued).cardId, amountPaise: 100 },
  })
  expect(charge.ok()).toBeTruthy()
  const body = await charge.json()
  expect(body.status).toBe('DECLINED')
  expect(body.declineReason).toBe('card is used')
})

test('the payment rail refuses a card for an order the policy engine blocked', async ({ request }) => {
  const id = await createAndRun(request, 'neha', REQUESTS.gpuServer)
  await expectScriptedAgent(request, id)
  await waitForStatus(request, id, 'ESCALATED')
  const [blocked] = await ordersFor(request, id)

  const card = await request.post(`${API}/payments/cards`, { headers: as('kavya'), data: { orderId: blocked.id, capPaise: 100 } })
  expect(card.status()).toBe(422)
  expect((await card.json()).error).toContain('policy blocked this order')
})

test('an approval only resumes the agent for the right approver', async ({ request }) => {
  const id = await createAndRun(request, 'arjun', REQUESTS.laptops)
  await expectScriptedAgent(request, id)
  await waitForStatus(request, id, 'AWAITING_APPROVAL')

  // Re-running while the manager has not decided must not create another order.
  expect((await request.post(`${API}/requests/${id}/run`, { headers: as('arjun') })).status()).toBe(202)
  await expect
    .poll(async () => (await events(request, id)).find((e) => e.type === 'AGENT_NOT_STARTED')?.summary)
    .toContain('waiting for manager approval')
  expect(await ordersFor(request, id)).toHaveLength(1)

  const tasks = (await (await request.get(`${API}/approvals?status=PENDING`, { headers: as('meera') })).json()) as {
    id: number
    orderId: number
  }[]
  const [order] = await ordersFor(request, id)
  const task = tasks.find((t) => t.orderId === order.id)!

  // Rohan manages OPS, not Arjun: refused.
  const wrong = await request.post(`${API}/approvals/${task.id}/decision`, {
    headers: as('rohan'),
    data: { decision: 'APPROVE', comment: 'not mine' },
  })
  expect(wrong.status()).toBe(403)

  // Meera rejects: the request is cancelled and nothing is paid.
  const reject = await request.post(`${API}/approvals/${task.id}/decision`, {
    headers: as('meera'),
    data: { decision: 'REJECT', comment: 'Too expensive' },
  })
  expect(reject.ok()).toBeTruthy()
  await waitForStatus(request, id, 'CANCELLED')
  expect((await events(request, id)).map((e) => e.type)).not.toContain('PAYMENT_CAPTURED')
})
