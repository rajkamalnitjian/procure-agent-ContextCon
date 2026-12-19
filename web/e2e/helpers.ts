import { expect, type APIRequestContext, type Page } from '@playwright/test'

/** Seeded demo users (V2__seed.sql). */
export const USERS = {
  meera: { id: 1, costCenter: 'ENG', email: 'meera@acme.test' }, // manager of Arjun
  arjun: { id: 2, costCenter: 'ENG', email: 'arjun@acme.test' },
  kavya: { id: 3, costCenter: 'FIN', email: 'kavya@acme.test' }, // finance, owns escalations
  rohan: { id: 4, costCenter: 'OPS', email: 'rohan@acme.test' }, // manager of Neha
  neha: { id: 5, costCenter: 'OPS', email: 'neha@acme.test' },
  priya: { id: 7, costCenter: 'SUPPLIER', email: 'deals@quickship.test' }, // QuickShip Tech's supplier login
} as const

/** Every seeded user gets this password on first start (DEMO_PASSWORD). */
export const DEMO_PASSWORD = 'demo1234'

export type UserKey = keyof typeof USERS

export const REQUESTS = {
  laptops: 'Need 20 laptops for the new Bangalore hires, 16GB RAM, under ₹15L total, by Jan 20',
  gpuServer: 'Buy one 8-GPU server for the ML team, budget Rs 40 lakh, by Jan 15',
  vague: 'We need 5 of the usual things asap',
  // Small enough to pass every rule, so the agent pays without asking anyone.
  monitors: 'Need 3 monitors for the design team, budget 1 lakh',
}

const API = '/api/v1'

/**
 * Headers that sign an API call in as one of the demo users without a password. The backend accepts them
 * only with AUTH_DEV_HEADER=true, which the e2e stack sets. The UI always signs in with a password.
 */
export const as = (user: UserKey) => ({ 'X-User-Id': String(USERS[user].id) })

export interface DecisionEvent {
  id: number
  type: string
  summary: string
  reason: string | null
  payload: string | null
}

export interface Order {
  id: number
  requestId: number
  totalPaise: number
  status: string
  poNumber: string | null
}

/** Signs out whoever is signed in, then signs in on the sign-in page and comes back to the current page. */
export async function signInAs(page: Page, user: UserKey) {
  const here = page.url().startsWith('http') ? new URL(page.url()) : null
  const next = here && !here.pathname.startsWith('/sign') ? here.pathname : '/'
  if (here) await page.evaluate(() => localStorage.clear())
  await page.goto(`/signin?next=${encodeURIComponent(next)}`)
  await page.getByLabel('Work email').fill(USERS[user].email)
  await page.getByLabel('Password', { exact: true }).fill(DEMO_PASSWORD)
  await page.getByRole('button', { name: 'Sign in', exact: true }).click()
  await expect(page).not.toHaveURL(/\/signin/)
}

/** Submits a request from the New request page and returns its id once the detail page opens. */
export async function submitRequest(page: Page, text: string): Promise<number> {
  await page.goto('/new')
  await page.getByRole('textbox').fill(text)
  await page.getByRole('button', { name: 'Send to agent' }).click()
  await page.waitForURL(/\/requests\/\d+$/)
  return Number(new URL(page.url()).pathname.split('/').pop())
}

/** The status badge next to the "Request #n" heading. */
export function requestStatus(page: Page) {
  return page.locator('section > .row.space .badge')
}

export function timeline(page: Page) {
  return page.locator('ol.timeline')
}

// ---------- API helpers (through the app's /api proxy) ----------

async function json<T>(request: APIRequestContext, path: string): Promise<T> {
  // Finance can read every request, order and event.
  const res = await request.get(API + path, { headers: as('kavya') })
  expect(res.ok(), `GET ${path} -> ${res.status()}`).toBeTruthy()
  return (await res.json()) as T
}

/** Creates a request and starts the agent, without the UI. */
export async function createAndRun(request: APIRequestContext, user: UserKey, text: string): Promise<number> {
  const created = await request.post(`${API}/requests`, {
    headers: as(user),
    data: { requesterId: USERS[user].id, costCenter: USERS[user].costCenter, text },
  })
  expect(created.status()).toBe(201)
  const { id } = (await created.json()) as { id: number }
  expect((await request.post(`${API}/requests/${id}/run`, { headers: as(user) })).status()).toBe(202)
  return id
}

export const getRequest = (request: APIRequestContext, id: number) =>
  json<{ id: number; status: string }>(request, `/requests/${id}`)

export const events = (request: APIRequestContext, id: number) =>
  json<DecisionEvent[]>(request, `/requests/${id}/events`)

export const runs = (request: APIRequestContext, id: number) =>
  json<{ id: number; model: string; status: string }[]>(request, `/requests/${id}/runs`)

export const quotes = (request: APIRequestContext, id: number) =>
  json<{ id: number; totalPaise: number; winner: boolean }[]>(request, `/requests/${id}/quotes`)

export async function ordersFor(request: APIRequestContext, id: number): Promise<Order[]> {
  return (await json<Order[]>(request, '/orders')).filter((o) => o.requestId === id)
}

export const budgets = (request: APIRequestContext) =>
  json<{ costCenter: string; period: string; spentPaise: number; reservedPaise: number }[]>(request, '/budgets')

export async function waitForStatus(request: APIRequestContext, id: number, status: string | RegExp, timeout = 60_000) {
  await expect
    .poll(async () => (await getRequest(request, id)).status, { timeout, message: `request ${id} status` })
    .toMatch(typeof status === 'string' ? new RegExp(`^${status}$`) : status)
  // The status changes inside a tool call, a moment before the agent run itself ends. Wait for that too,
  // or a follow-up POST /run is skipped as "already in progress" instead of being judged on its merits.
  await expect
    .poll(async () => (await runs(request, id)).some((r) => r.status === 'RUNNING'), {
      timeout,
      message: `request ${id} agent run to finish`,
    })
    .toBe(false)
}

export function payload<T = Record<string, unknown>>(e: DecisionEvent): T {
  return JSON.parse(e.payload ?? '{}') as T
}

/** Every test must run against the scripted agent, or the results are not deterministic. */
export async function expectScriptedAgent(request: APIRequestContext, id: number) {
  await expect.poll(async () => (await runs(request, id)).length).toBeGreaterThan(0)
  const [first] = await runs(request, id)
  expect(first.model, 'the e2e tests need the scripted agent: run the stack with ANTHROPIC_API_KEY empty').toBe(
    'scripted',
  )
}
