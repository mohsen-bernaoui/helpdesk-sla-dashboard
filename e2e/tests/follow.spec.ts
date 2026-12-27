import { expect, test } from '@playwright/test';
import { createTicket, demoSignIn, expectAccessible } from './support';

test('a customer follows a ticket and answers, without signing in', async ({ browser }) => {
  const agent = await demoSignIn(browser, /Enter as supervisor/);
  const subject = `Follow me ${Date.now()}`;
  await createTicket(agent, subject, 'Medium');
  await agent.getByRole('button', { name: 'Start work' }).click();
  await agent.getByRole('button', { name: 'Wait on customer' }).click();
  const link = agent.getByRole('link', { name: "Customer's page" });

  const customer = await (await browser.newContext()).newPage();
  await customer.goto((await link.getAttribute('href'))!);
  await expect(customer.getByRole('heading', { name: subject })).toBeVisible();
  await expect(customer.getByText('We are waiting for your answer.')).toBeVisible();
  await expectAccessible(customer, 'follow page');

  await customer.getByLabel('Your answer').fill('It still happens on my phone.');
  await customer.getByRole('button', { name: 'Send message' }).click();
  await expect(customer.getByText('It still happens on my phone.')).toBeVisible();
  // Answering hands the ticket back to the team, and their screen shows it without a reload.
  await expect(customer.getByText('We are working on it.')).toBeVisible();
  await expect(agent.getByText('It still happens on my phone.')).toBeVisible();
});
