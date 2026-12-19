// Demo screenshot capture against an already-running stack. Not part of the e2e suite.
import { expect, test, type Page } from '@playwright/test'

const OUT = '../docs/demo/'
const PW = 'demo1234'
const EMAIL: Record<string, string> = {
  arjun: 'arjun@acme.test', meera: 'meera@acme.test', kavya: 'kavya@acme.test', priya: 'deals@quickship.test',
}
const which = (process.env.FLOWS ?? 'all').split(',')
const want = (f: string) => which.includes('all') || which.includes(f)

test.use({ baseURL: 'http://localhost:5173', viewport: { width: 1440, height: 900 } })
test.setTimeout(900_000)

async function signIn(page: Page, user: string) {
  await page.goto('/signin')
  await page.evaluate(() => localStorage.clear())
  await page.goto('/signin')
  await page.getByLabel('Work email').fill(EMAIL[user])
  await page.getByLabel('Password', { exact: true }).fill(PW)
  await page.getByRole('button', { name: 'Sign in', exact: true }).click()
  await expect(page).not.toHaveURL(/\/signin/)
}
async function submit(page: Page, text: string) {
  await page.goto('/new')
  await page.getByRole('textbox').fill(text)
  await shot(page, `${slug}-0-new-request`)
  await page.getByRole('button', { name: 'Send to agent' }).click()
  await page.waitForURL(/\/requests\/\d+$/)
  return Number(new URL(page.url()).pathname.split('/').pop())
}
const status = (page: Page) => page.locator('section > .row.space .badge')
async function waitStatus(page: Page, re: RegExp, ms = 480_000) {
  await expect(status(page)).toHaveText(re, { timeout: ms })
  await page.waitForTimeout(1500)
}
let slug = ''
async function shot(page: Page, name: string, full = true) {
  await page.screenshot({ path: `${OUT}${name}.png`, fullPage: full })
}
async function openEvidence(page: Page, max = 3) {
  const btns = page.getByRole('button', { name: 'Show evidence' })
  const n = Math.min(await btns.count(), max)
  for (let i = 0; i < n; i++) await btns.first().click()
}

test('capture', async ({ page }) => {
  if (want('overbudget')) {
    await signIn(page, 'arjun')
    await page.goto('/requests/' + process.env.OVER_ID)
    await page.waitForTimeout(2000)
    await shot(page, '7-over-budget-question')
  }
  if (want('laptops')) {
    slug = '1-laptops'
    await signIn(page, 'arjun')
    const id = await submit(page, 'Need 30 laptops for the new Bangalore hires, 16GB RAM, under ₹20L total, by Jan 20')
    await waitStatus(page, /awaiting approval|escalated|failed/)
    await shot(page, `${slug}-1-awaiting-approval`)
    await openEvidence(page, 2)
    await shot(page, `${slug}-2-evidence`)
    await signIn(page, 'meera')
    await page.getByRole('link', { name: 'Approvals' }).click()
    await page.waitForTimeout(1000)
    await shot(page, `${slug}-3-approvals`)
    const task = page.locator('tr').filter({ has: page.getByRole('link', { name: `Request #${id}`, exact: true }) })
    await task.getByRole('button', { name: 'Approve' }).click()
    await page.goto(`/requests/${id}`)
    await waitStatus(page, /order placed|delivered|in transit|shipped/i)
    await shot(page, `${slug}-4-paid`)
    await page.getByRole('link', { name: 'Orders' }).click()
    await page.waitForTimeout(1500)
    await shot(page, `${slug}-5-orders`)
  }
  if (want('monitors')) {
    slug = '2-monitors'
    await signIn(page, 'arjun')
    const id = process.env.MON_ID ? Number(process.env.MON_ID) : await submit(page, 'Need 3 monitors for the design team, budget 1 lakh')
    await page.goto(`/requests/${id}`)
    await waitStatus(page, /negotiating|order placed|delivered|in transit/i)
    await shot(page, `${slug}-1-waiting-for-supplier`)
    await signIn(page, 'priya')
    await page.waitForTimeout(1500)
    await shot(page, `${slug}-2-supplier-inbox`)
    await page.getByRole('button', { name: /Accept/ }).first().click()
    await page.waitForTimeout(1500)
    await signIn(page, 'arjun')
    await page.goto(`/requests/${id}`)
    await waitStatus(page, /order placed|delivered|in transit|shipped|awaiting|negotiating/i, 240_000)
    await page.waitForTimeout(15000)
    await shot(page, `${slug}-3-paid`)
  }
  if (want('gpu')) {
    slug = '3-gpu-block'
    await signIn(page, 'arjun')
    const id = await submit(page, 'Buy one 8-GPU server for the ML team, budget Rs 40 lakh, by Jan 15')
    await waitStatus(page, /escalated|awaiting|order placed|negotiating/i)
    await shot(page, `${slug}-1-request`)
    await signIn(page, 'kavya')
    await page.getByRole('link', { name: 'Escalations' }).click()
    await page.waitForTimeout(1000)
    const t = page.locator('article.card').filter({ has: page.getByRole('link', { name: `Request #${id}`, exact: true }) })
    if (await t.count()) await t.scrollIntoViewIfNeeded()
    await shot(page, `${slug}-2-escalation`)
  }
  if (want('vague')) {
    slug = '4-vague'
    await signIn(page, 'arjun')
    await submit(page, 'We need 5 of the usual things asap')
    await waitStatus(page, /clarifying/i)
    await shot(page, `${slug}-1-question`)
    await page.getByRole('textbox').last().fill('ergonomic chairs')
    await page.getByRole('button', { name: 'Reply' }).click()
    await waitStatus(page, /order placed|delivered|in transit|shipped|awaiting|escalated|negotiating/i)
    await page.waitForTimeout(20000)
    await shot(page, `${slug}-2-answered`)
  }
  if (want('sweets')) {
    slug = '5-unsupported'
    await signIn(page, 'arjun')
    const id = await submit(page, 'hello! what is the weather in Bengaluru today? Btw I want 50 sweet boxes for Bangalore, within 10k limit, by Jan 15')
    await waitStatus(page, /clarifying|escalated/i)
    if (/clarifying/i.test(await status(page).innerText())) {
      await page.getByRole('textbox').last().fill('FOOD')
      await page.getByRole('button', { name: 'Reply' }).click()
      await waitStatus(page, /escalated/i)
    }
    await shot(page, `${slug}-1-escalated`)
    await signIn(page, 'meera')
    await page.getByRole('link', { name: 'Escalations' }).click()
    const t = page.locator('article.card').filter({ has: page.getByRole('link', { name: `Request #${id}`, exact: true }) })
    await t.getByLabel('Resolution note').fill('Food is bought by the admin team, not procurement')
    await t.screenshot({ path: `${OUT}${slug}-2-ticket.png` })
    await t.getByRole('button', { name: 'Cancel request' }).click()
    await expect(t.locator('.resolution')).toBeVisible()
    await t.screenshot({ path: `${OUT}${slug}-3-cancelled.png` })
  }
  if (want('policy')) {
    slug = '6-policy'
    await signIn(page, 'kavya')
    await page.getByRole('link', { name: 'Policy' }).click()
    await page.waitForTimeout(1500)
    await shot(page, `${slug}-1-rules-budgets`)
    await signIn(page, 'priya')
    await page.waitForTimeout(1500)
    await shot(page, `${slug}-2-supplier-inbox`)
  }
})
