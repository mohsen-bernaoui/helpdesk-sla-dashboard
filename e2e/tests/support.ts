import AxeBuilder from '@axe-core/playwright';
import { Browser, expect, Page } from '@playwright/test';

export async function signIn(browser: Browser, username: string): Promise<Page> {
  const page = await (await browser.newContext()).newPage();
  await page.goto('/login');
  await page.getByLabel('Username').fill(username);
  await page.getByLabel('Password').fill('demo1234');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible();
  await expect(page.getByRole('status').filter({ hasText: 'Live' })).toBeVisible();
  return page;
}

export async function demoSignIn(browser: Browser, name: RegExp): Promise<Page> {
  const page = await (await browser.newContext()).newPage();
  await page.goto('/login');
  await page.getByRole('button', { name }).click();
  await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible();
  return page;
}

export async function createTicket(page: Page, subject: string, priority: string): Promise<void> {
  await page.getByRole('link', { name: 'Queue', exact: true }).click();
  await page.getByRole('link', { name: 'New ticket' }).click();
  await page.getByLabel('Customer name').fill('Jordan Lee');
  await page.getByLabel('Customer email').fill('jordan.lee@example.com');
  await page.getByLabel('Subject').fill(subject);
  await page.getByLabel('What happened').fill('Steps to reproduce are attached to the call notes.');
  await page.getByLabel('Category').selectOption({ label: 'Bug report (Technical)' });
  await page.getByLabel('Priority').selectOption({ label: priority });
  await page.getByRole('button', { name: 'Create ticket' }).click();
  await expect(page.getByRole('heading', { name: new RegExp(subject) })).toBeVisible();
}

export async function expectAccessible(page: Page, name: string): Promise<void> {
  const { violations } = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'])
    .analyze();
  const found = violations.map((v) => `${v.id} (${v.impact}): ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`);
  expect(found, `accessibility problems on ${name}`).toEqual([]);
}
