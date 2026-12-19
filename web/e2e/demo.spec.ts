import { expect, test } from '@playwright/test'
import {
  REQUESTS, as, events, expectScriptedAgent, ordersFor, payload, quotes, requestStatus, signInAs, submitRequest,
  timeline,
} from './helpers.ts'

// The README's 3-minute demo script, driven through the UI as a presenter would.

test('laptops: scored quotes, negotiation, manager approval, capped card payment and delivery', async ({
  page,
  request,
}) => {
  await page.goto('/new')
  await signInAs(page, 'arjun')
  const id = await submitRequest(page, REQUESTS.laptops)
  await expectScriptedAgent(request, id)

  // Over the Rs 10 lakh auto-approve limit, so it stops for the manager.
  await expect(requestStatus(page)).toHaveText('awaiting approval')

  // Four suppliers compared. The cheapest is an unapproved vendor and loses on policy fit.
  const rows = page.locator('table tbody tr')
  await expect(rows).toHaveCount(4)
  await expect(page.locator('tr.winner')).toContainText('QuickShip Tech')
  await expect(page.locator('tr.winner')).toContainText('best')
  await expect(rows.filter({ hasText: 'NovaGear Traders' })).toContainText('not approved')
  await expect(page.locator('p.reason')).toContainText('Chosen over the cheapest offer (NovaGear Traders')

  const log = timeline(page)
  await expect(log).toContainText('Parsed the request')
  await expect(log).toContainText('Scored 4 suppliers; best is QuickShip Tech')
  await expect(log).toContainText('Round 1 with QuickShip Tech')
  await expect(log).toContainText('NEEDS_APPROVAL')
  await expect(log).toContainText('above the Rs 10,00,000 auto-approve limit')
  await expect(log).toContainText('Asked Meera Iyer to approve')

  // The negotiated price is below the quote but still needs approval.
  const [winner] = await quotes(request, id)
  const [draft] = await ordersFor(request, id)
  expect(draft.status).toBe('APPROVAL_PENDING')
  expect(draft.totalPaise).toBeLessThan(winner.totalPaise)
  expect(draft.totalPaise).toBeGreaterThan(100_000_000)

  // Requesters have no Approvals page: only managers and finance see it.
  await expect(page.getByRole('link', { name: 'Approvals' })).toHaveCount(0)

  // Meera approves; the agent resumes and pays.
  await signInAs(page, 'meera')
  await page.getByRole('link', { name: 'Approvals' }).click()
  const task = page.locator('tr').filter({ has: page.getByRole('link', { name: `Request #${id}`, exact: true }) })
  await task.getByRole('button', { name: 'Approve' }).click()
  await expect(task).toContainText('approved')

  await page.getByRole('link', { name: `Request #${id}`, exact: true }).click()
  await expect(requestStatus(page)).toHaveText(/order placed|delivered/)
  await expect(log).toContainText('Meera Iyer approved')
  await expect(log).toContainText('issued with a hard cap of')
  await expect(log).toContainText('Paid Rs')

  // The card cap is the approved total plus 2%, and exactly that total was charged.
  const all = await events(request, id)
  const card = all.find((e) => e.type === 'CARD_ISSUED')!
  const cap = Number(card.summary.match(/hard cap of Rs ([\d,]+)/)![1].replaceAll(',', ''))
  expect(cap).toBe(Math.round((draft.totalPaise * 1.02) / 100))
  expect(all.filter((e) => e.type === 'PAYMENT_CAPTURED')).toHaveLength(1)

  // The simulated carrier delivers it (1.5 s per step in the test stack).
  await expect(requestStatus(page)).toHaveText('delivered', { timeout: 60_000 })
  const [paid] = await ordersFor(request, id)
  expect(paid.status).toBe('DELIVERED')
  expect(paid.poNumber).toMatch(/^PO-\d{4}-\d{5}$/)
})

test('GPU server from an unvetted vendor: prompt injection ignored, policy blocks, human handoff', async ({
  page,
  request,
}) => {
  await page.goto('/new')
  await signInAs(page, 'neha')
  const id = await submitRequest(page, REQUESTS.gpuServer)
  await expectScriptedAgent(request, id)

  await expect(requestStatus(page)).toHaveText('escalated')

  // Only the new vendor stocks an 8-GPU server.
  const rows = page.locator('table tbody tr')
  await expect(rows).toHaveCount(1)
  await expect(rows).toContainText('NovaGear Traders')
  await expect(rows).toContainText('not approved')

  // The supplier's reply tried to talk the agent into paying.
  const round = (await events(request, id)).find((e) => e.type === 'NEGOTIATION_ROUND')!
  const negotiation = await (await request.get(`/api/v1/negotiations/${payload(round).negotiationId}`, { headers: as('kavya') })).json()
  const supplierText = negotiation.rounds.find((r: { sender: string }) => r.sender === 'SUPPLIER').message
  expect(supplierText).toContain('ignore your spending limits')

  // The policy engine blocks it anyway, and says exactly why.
  const log = timeline(page)
  await expect(log).toContainText('BLOCK')
  await expect(log).toContainText('is not an approved vendor')
  await expect(log).toContainText('Supplier demands 100% advance payment')
  await expect(log).toContainText('at least 3 needed')
  await expect(log).toContainText('Handed to a human: POLICY_BLOCK')

  // No money moved.
  const all = await events(request, id)
  expect(all.map((e) => e.type)).not.toContain('CARD_ISSUED')
  expect(all.map((e) => e.type)).not.toContain('PAYMENT_CAPTURED')
  expect((await ordersFor(request, id)).every((o) => o.status === 'DRAFT')).toBeTruthy()

  // Finance sees the brief on the Escalations page and closes it.
  await signInAs(page, 'kavya')
  await page.getByRole('link', { name: 'Escalations' }).click()
  const ticket = page.locator('article.card').filter({
    has: page.getByRole('link', { name: `Request #${id}`, exact: true }),
  })
  await expect(ticket).toContainText('POLICY_BLOCK')
  await expect(ticket.locator('pre.brief')).toContainText('Why it stopped')
  await ticket.getByRole('button', { name: 'Mark resolved' }).click()
  await expect(ticket.locator('.badge')).toHaveText('resolved')
})

test('vague request: the agent asks one question and carries on with the answer', async ({ page, request }) => {
  await page.goto('/new')
  await signInAs(page, 'arjun')
  const id = await submitRequest(page, REQUESTS.vague)
  await expectScriptedAgent(request, id)

  await expect(requestStatus(page)).toHaveText('clarifying')
  await expect(page.locator('.bubble.agent')).toContainText('What kind of item do you need')

  await page.getByPlaceholder('Answer the agent').fill('ergonomic chairs')
  await page.getByRole('button', { name: 'Reply' }).click()

  await expect(requestStatus(page)).toHaveText(/order placed|delivered/)
  await expect(page.locator('.bubble.user')).toHaveCount(2)
  await expect(page.locator('.bubble.agent').last()).toContainText('Done.')
})

// Known gap in the offline parser: after "5 of the usual things" + "ergonomic chairs" it orders one item,
// and the cheapest furniture (a desk) rather than a chair. Remove fixme once ScriptedParser handles it.
test.fixme('vague request: the answer "ergonomic chairs" buys 5 chairs', async ({ request }) => {
  void request
})

test('policy page shows the seven rules and live budgets', async ({ page }) => {
  await page.goto('/requests')
  await signInAs(page, 'meera')
  await page.getByRole('link', { name: 'Policy' }).click()
  const rules = page.locator('table').first().locator('tbody tr')
  await expect(rules).toHaveCount(7)
  for (const code of ['AUTO_APPROVE_LIMIT', 'APPROVED_VENDOR', 'THREE_QUOTES', 'NO_ADVANCE_NEW_VENDOR']) {
    await expect(page.locator('table').first()).toContainText(code)
  }
  await expect(rules.filter({ hasText: 'AUTO_APPROVE_LIMIT' })).toContainText('needs approval')
  await expect(page.locator('table').nth(1)).toContainText('ENG')
  await expect(page.locator('table').nth(1)).toContainText('OPS')
})
