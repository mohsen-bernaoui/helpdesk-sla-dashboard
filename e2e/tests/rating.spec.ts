import { expect, test } from '@playwright/test';
import { createTicket, demoSignIn, expectAccessible } from './support';

test('a customer rates a resolved ticket once, without signing in', async ({ browser }) => {
  const agent = await demoSignIn(browser, /Enter as supervisor/);
  await createTicket(agent, `Rate me ${Date.now()}`, 'Low');
  await agent.getByRole('button', { name: 'Start work' }).click();
  await agent.getByRole('button', { name: 'Resolve' }).click();
  const link = agent.getByRole('link', { name: 'Open the rating page' });
  await expect(link).toBeVisible();

  const customer = await (await browser.newContext()).newPage();
  await customer.goto((await link.getAttribute('href'))!);
  await expectAccessible(customer, 'rating page');
  // The radio itself is visually hidden; people press the numbered tile around it.
  await customer.locator('label').filter({ hasText: /^\s*4\s*$/ }).click();
  await expect(customer.getByRole('radio', { name: '4' })).toBeChecked();
  await customer.getByRole('button', { name: 'Send rating' }).click();
  await expect(customer.getByText('Thank you')).toBeVisible();
  await customer.reload();
  await expect(customer.getByText(/already/i)).toBeVisible();

  // The agent's screen updates without a reload.
  await expect(agent.getByText('4 out of 5')).toBeVisible();
});

test('the report downloads for a supervisor and the chart has a table', async ({ browser }) => {
  const page = await demoSignIn(browser, /Enter as supervisor/);
  await expectAccessible(page, 'dashboard');
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Export CSV' }).click();
  expect((await download).suggestedFilename()).toMatch(/^sla-report-\d{4}-\d{2}-\d{2}\.csv$/);
  await page.getByText('Show the numbers').click();
  await expect(page.getByRole('table', { name: /30 days/ })).toBeVisible();
});
