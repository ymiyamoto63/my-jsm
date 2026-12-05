import { expect, signOut, test } from './fixtures'

test('an agent moves a request to the right service and the old link follows it', async ({
  page,
  signIn,
}) => {
  const summary = `VPN の相談 ${String(Date.now())}`
  await signIn('customer', 'portal/SYS')
  await page.getByRole('link', { name: /使い方の質問/ }).click()
  await page.getByLabel('要約').fill(summary)
  await page.getByRole('button', { name: '送信' }).click()
  await expect(page.getByText(summary)).toBeVisible()
  const oldKey = page.url().split('/').at(-1) ?? ''
  expect(oldKey).toMatch(/^SYS-/)
  await signOut(page)

  await signIn('agent', `queue/${oldKey}`)
  const card = page.getByRole('region', { name: 'ほかのサービスへ移す' })
  await card.getByRole('button', { name: '移す先を選ぶ' }).click()
  await card.getByLabel('移す先のサービス').selectOption({ label: 'ネットワーク' })
  await card.getByLabel('移す先のリクエストタイプ').selectOption({ label: '通信の障害' })
  await card.getByRole('button', { name: '移す', exact: true }).click()
  await expect(page).toHaveURL(/\/queue\/NET-\d+$/)
  const newKey = page.url().split('/').at(-1) ?? ''
  await expect(
    page.getByText(`このシステムへの問い合わせ から ネットワーク へ移しました`),
  ).toBeVisible()
  await signOut(page)

  await signIn('customer', `requests/${oldKey}`)
  await expect(page).toHaveURL(new RegExp(`/requests/${newKey}$`))
  await expect(page.getByText(summary)).toBeVisible()
})
