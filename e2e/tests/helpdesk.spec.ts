import { expect, test } from '@playwright/test';
import { createTicket, expectAccessible, signIn } from './support';

test('a new ticket appears on a colleague screen without a reload', async ({ browser }) => {
  const supervisor = await signIn(browser, 'sam');
  await supervisor.getByRole('link', { name: 'Queue', exact: true }).click();
  await expect(supervisor.getByRole('heading', { name: 'Ticket queue' })).toBeVisible();

  const agent = await signIn(browser, 'amy');
  const subject = `Live update ${Date.now()}`;
  await createTicket(agent, subject, 'Urgent');

  await expect(supervisor.getByRole('link', { name: new RegExp(subject) })).toBeVisible();
});

test('a missed deadline alerts everyone who is signed in', async ({ browser }) => {
  const supervisor = await signIn(browser, 'sam');
  await supervisor.getByRole('link', { name: 'SLA targets' }).click();
  const urgent = supervisor.getByRole('listitem').filter({ hasText: 'Urgent' });
  const first = urgent.getByLabel('First response');
  const resolution = urgent.getByLabel('Resolution');
  await expect(first).toBeVisible();
  const original = [await first.inputValue(), await resolution.inputValue()];

  try {
    await first.fill('1');
    await urgent.getByRole('button', { name: 'Save Urgent targets' }).click();
    await expect(supervisor.getByText('Urgent targets saved')).toBeVisible();

    const agent = await signIn(browser, 'amy');
    const subject = `Breach ${Date.now()}`;
    await createTicket(agent, subject, 'Urgent');

    // One minute to the deadline, plus up to one scan interval.
    await expect(supervisor.getByRole('alert').filter({ hasText: subject })).toBeAttached({ timeout: 100_000 });
  } finally {
    await first.fill(original[0]);
    await resolution.fill(original[1]);
    await urgent.getByRole('button', { name: 'Save Urgent targets' }).click();
  }
});

test('an agent can work a ticket from open to resolved', async ({ browser }) => {
  const agent = await signIn(browser, 'amy');
  await createTicket(agent, `Work ${Date.now()}`, 'Medium');

  await agent.getByRole('button', { name: 'Start work' }).click();
  await agent.getByLabel('Reply to customer').fill('We are looking into it.');
  await agent.getByRole('button', { name: 'Send reply' }).click();
  await expect(agent.getByText('We are looking into it.')).toBeVisible();
  await agent.getByRole('button', { name: 'Wait on customer' }).click();
  await expect(agent.getByText('Paused').first()).toBeVisible();
  await agent.getByRole('button', { name: 'Resume work' }).click();
  await agent.getByRole('button', { name: 'Resolve ticket' }).click();
  await expect(agent.getByText('Met its deadlines')).toBeVisible();
});

test('a failed background refresh keeps the screen and the half-written reply', async ({ browser }) => {
  const agent = await signIn(browser, 'amy');
  const subject = `Draft ${Date.now()}`;
  await createTicket(agent, subject, 'Low');
  await agent.getByLabel('Reply to customer').fill('Half written');

  await agent.route(/\/api\/tickets\/\d+$/, (route) => route.fulfill({ status: 503 }));
  const colleague = await signIn(browser, 'sam');
  await colleague.getByRole('link', { name: 'Queue', exact: true }).click();
  await colleague.getByRole('link', { name: new RegExp(subject) }).click();
  await colleague.getByRole('button', { name: 'Start work' }).click();

  await expect(agent.getByText('The ticket did not load')).toBeVisible();
  await expect(agent.getByLabel('Reply to customer')).toHaveValue('Half written');
});

for (const theme of ['light', 'dark'] as const) {
  test(`every screen passes the automated accessibility checks in ${theme}`, async ({ browser }) => {
    const page = await (await browser.newContext({ colorScheme: theme, reducedMotion: 'reduce' })).newPage();
    await page.goto('/login');
    await expect(page.getByRole('button', { name: 'Sign in' })).toBeVisible();
    await expectAccessible(page, 'sign in');
    await page.getByLabel('Username').fill('sam');
    await page.getByLabel('Password').fill('demo1234');
    await page.getByRole('button', { name: 'Sign in' }).click();

    await expect(page.getByText('SLA met, last 7 days')).toBeVisible();
    await expectAccessible(page, 'dashboard');

    await page.getByRole('link', { name: 'Queue', exact: true }).click();
    await expect(page.getByRole('table')).toBeVisible();
    await expectAccessible(page, 'queue');

    await page.getByRole('table').getByRole('link').first().click();
    await expect(page.getByRole('heading', { name: 'Conversation' })).toBeVisible();
    await expectAccessible(page, 'ticket');

    await page.getByRole('link', { name: 'Queue', exact: true }).click();
    await page.getByRole('link', { name: 'New ticket' }).click();
    await page.getByRole('button', { name: 'Create ticket' }).click();
    await expectAccessible(page, 'new ticket with errors');

    await page.getByRole('link', { name: 'SLA targets' }).click();
    await expect(page.getByRole('button', { name: 'Save Low targets' })).toBeVisible();
    await expectAccessible(page, 'SLA targets');
  });
}
