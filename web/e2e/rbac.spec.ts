import { expect, test } from '@playwright/test'
import { REQUESTS, as, createAndRun, expectScriptedAgent, signInAs, waitForStatus } from './helpers.ts'

// Role-based access: each role sees only its pages, and the API refuses the rest, whatever the UI shows.

const API = '/api/v1'

test('the API needs a signed-in user and checks the role and the owner', async ({ request }) => {
  expect((await request.get(`${API}/requests`)).status()).toBe(401)

  const id = await createAndRun(request, 'arjun', REQUESTS.monitors)
  await expectScriptedAgent(request, id)
  await waitForStatus(request, id, /ORDER_PLACED|DELIVERED/)

  // Arjun's own request: his, his manager's (same cost center) and finance can read it. Neha and Rohan (OPS) cannot.
  for (const user of ['arjun', 'meera', 'kavya'] as const) {
    expect((await request.get(`${API}/requests/${id}`, { headers: as(user) })).status(), user).toBe(200)
  }
  for (const user of ['neha', 'rohan'] as const) {
    expect((await request.get(`${API}/requests/${id}`, { headers: as(user) })).status(), user).toBe(403)
  }
  const nehaList = await (await request.get(`${API}/requests`, { headers: as('neha') })).json()
  expect(nehaList.map((r: { id: number }) => r.id)).not.toContain(id)

  // Requesters can't approve, see policy or pay; suppliers can't see requests.
  expect((await request.get(`${API}/approvals`, { headers: as('arjun') })).status()).toBe(403)
  expect((await request.get(`${API}/policy/rules`, { headers: as('arjun') })).status()).toBe(403)
  expect((await request.post(`${API}/payments/cards`, { headers: as('meera'), data: {} })).status()).toBe(403)
  expect((await request.get(`${API}/requests`, { headers: { 'X-User-Id': '7' } })).status()).toBe(403)
})

test('a supplier only sees the supplier inbox and their own negotiations', async ({ page, request }) => {
  const quickShip = { 'X-User-Id': '7' }
  const novaGear = { 'X-User-Id': '9' }
  const mine = await (await request.get(`${API}/negotiations`, { headers: quickShip })).json()
  for (const v of mine) expect(v.negotiation.supplierId).toBe(2)
  const theirs = await (await request.get(`${API}/negotiations`, { headers: novaGear })).json()
  for (const v of theirs) expect(v.negotiation.supplierId).toBe(4)
  if (mine.length > 0) {
    const other = await request.get(`${API}/negotiations/${mine[0].negotiation.id}`, { headers: novaGear })
    expect(other.status()).toBe(403)
  }

  await page.goto('/new')
  await signInAs(page, 'priya')
  await expect(page).toHaveURL(/\/supplier$/)
  const nav = page.getByRole('navigation')
  await expect(nav.getByRole('link')).toHaveText(['Supplier inbox'])
  await page.goto('/requests')
  await expect(page).toHaveURL(/\/supplier$/)
})

test('each role sees its own pages', async ({ page }) => {
  const expected = {
    arjun: ['New request', 'Requests', 'Orders'],
    meera: ['New request', 'Requests', 'Approvals', 'Orders', 'Escalations', 'Policy'],
    kavya: ['Requests', 'Approvals', 'Orders', 'Escalations', 'Policy'],
  } as const
  await page.goto('/requests')
  for (const [user, links] of Object.entries(expected)) {
    await signInAs(page, user as keyof typeof expected)
    await expect(page.getByRole('navigation').getByRole('link'), user).toHaveText([...links])
  }
})

test('sign-in checks the password, and the API needs the session token', async ({ request }) => {
  const wrong = await request.post(`${API}/auth/login`, { data: { email: 'arjun@acme.test', password: 'nope-nope' } })
  expect(wrong.status()).toBe(401)
  expect((await request.get(`${API}/requests`)).status()).toBe(401)
  expect((await request.get(`${API}/requests`, { headers: { Authorization: 'Bearer forged.token' } })).status()).toBe(401)

  const ok = await request.post(`${API}/auth/login`, { data: { email: 'ARJUN@acme.test', password: 'demo1234' } })
  expect(ok.status()).toBe(200)
  const { token, user } = (await ok.json()) as { token: string; user: Record<string, unknown> }
  expect(user.email).toBe('arjun@acme.test')
  expect(user).not.toHaveProperty('passwordHash')
  const me = await request.get(`${API}/auth/me`, { headers: { Authorization: `Bearer ${token}` } })
  expect((await me.json()).id).toBe(2)
})

test('a new requester can sign up, lands on New request, and can sign out', async ({ page }) => {
  const email = `new.hire.${Date.now()}@acme.test`
  await page.goto('/requests')
  await expect(page).toHaveURL(/\/signin\?next=%2Frequests$/)
  await page.getByRole('link', { name: 'Create an account' }).click()
  await page.getByLabel('Full name').fill('New Hire')
  await page.getByLabel('Work email').fill(email)
  await page.getByLabel('Team').selectOption('OPS')
  await page.getByLabel('Password', { exact: true }).fill('Str0ng!pass')
  await page.getByLabel(/purchasing policy/).check()
  await page.getByRole('button', { name: 'Create account' }).click()
  await expect(page).toHaveURL(/\/new$/)
  await expect(page.getByRole('navigation').getByRole('link')).toHaveText(['New request', 'Requests', 'Orders'])

  await page.getByRole('button', { name: 'Sign out' }).click()
  await expect(page).toHaveURL(/\/signin/)
  await page.goto('/signup')
  await page.getByLabel('Full name').fill('Again')
  await page.getByLabel('Work email').fill(email)
  await page.getByLabel('Password', { exact: true }).fill('Str0ng!pass')
  await page.getByLabel(/purchasing policy/).check()
  await page.getByRole('button', { name: 'Create account' }).click()
  await expect(page.getByRole('alert')).toContainText('already exists')
})
