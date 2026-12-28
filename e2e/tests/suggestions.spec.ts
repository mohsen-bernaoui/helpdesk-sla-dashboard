import { expect, test } from '@playwright/test';
import { demoSignIn, expectAccessible } from './support';

test('a new ticket is offered a category and priority from its wording', async ({ browser }) => {
  const agent = await demoSignIn(browser, /Enter as agent/);
  const errors: string[] = [];
  agent.on('console', (message) => message.type() === 'error' && errors.push(message.text()));

  await agent.getByRole('link', { name: 'Queue', exact: true }).click();
  await agent.getByRole('link', { name: 'New ticket' }).click();
  await agent.getByLabel('Subject').fill('I was billed twice this month');
  await agent.getByLabel('What happened').fill('The amount left my account two times.');
  await expect(agent.getByText('From the wording:')).toContainText('Invoice question');
  await expectAccessible(agent, 'new ticket with a suggestion');

  // Nothing is chosen until the agent says so.
  await expect(agent.getByLabel('Category')).toHaveValue('');
  await agent.getByRole('button', { name: 'Use suggestion' }).click();
  await expect(agent.getByLabel('Category')).toBeFocused();
  await expect(agent.getByLabel('Category').locator('option:checked')).toContainText('Invoice question');
  await expect(agent.getByText('From the wording:')).toBeHidden();
  expect(errors).toEqual([]);
});

test('an open ticket shows how the same problem ended before', async ({ browser }) => {
  const agent = await demoSignIn(browser, /Enter as supervisor/);
  await agent.getByRole('link', { name: 'Queue', exact: true }).click();
  await agent.getByRole('link', { name: /Cannot sign in after password reset/ }).first().click();

  const past = agent.getByRole('region', { name: 'Solved before' });
  await expect(past.getByRole('link')).toHaveText([/^#\d+ Cannot sign in after password reset$/]);
  await expectAccessible(agent, 'ticket with past tickets');
});
