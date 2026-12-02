import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

// The theme is shared module state, so each test loads a fresh copy
async function loadTheme() {
  vi.resetModules()
  const { useTheme, THEME_KEY } = await import('../useTheme')
  return { ...useTheme(), THEME_KEY }
}

function systemPrefersDark(dark: boolean) {
  vi.stubGlobal('matchMedia', () => ({ matches: dark, addEventListener: () => {} }))
}

const isDark = () => document.documentElement.classList.contains('dark')

describe('useTheme', () => {
  beforeEach(() => {
    localStorage.clear()
    document.documentElement.classList.remove('dark')
  })
  afterEach(() => vi.unstubAllGlobals())

  it('follows the system setting until the user picks', async () => {
    systemPrefersDark(true)
    const { theme } = await loadTheme()

    expect(theme.value).toBe('dark')
    expect(isDark()).toBe(true)
  })

  it("keeps the user's choice over the system setting", async () => {
    systemPrefersDark(true)
    localStorage.setItem('claimdesk.theme', 'light')
    const { theme } = await loadTheme()

    expect(theme.value).toBe('light')
    expect(isDark()).toBe(false)
  })

  it('switches and remembers the choice', async () => {
    systemPrefersDark(false)
    const { theme, toggle, THEME_KEY } = await loadTheme()

    toggle()
    expect(theme.value).toBe('dark')
    expect(isDark()).toBe(true)
    expect(localStorage.getItem(THEME_KEY)).toBe('dark')

    toggle()
    expect(isDark()).toBe(false)
    expect(localStorage.getItem(THEME_KEY)).toBe('light')
  })
})
