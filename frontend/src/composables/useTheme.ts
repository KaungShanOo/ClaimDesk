import { readonly, ref } from 'vue'

// Day or night colours. Until the user picks one, the app follows the system setting, live; once they pick, their
// choice is kept in this browser. index.html applies the same rule before the app loads, so the page never flashes
// the wrong colours.

export type Theme = 'light' | 'dark'

export const THEME_KEY = 'claimdesk.theme'

const systemDark = () => window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false

function stored(): Theme | null {
  try {
    const value = localStorage.getItem(THEME_KEY)
    return value === 'light' || value === 'dark' ? value : null
  } catch {
    // Storage can be blocked (some private modes); the theme then just isn't remembered
    return null
  }
}

function apply(next: Theme) {
  theme.value = next
  document.documentElement.classList.toggle('dark', next === 'dark')
}

// Module-level so every component shares one theme and one system listener
const theme = ref<Theme>(stored() ?? (systemDark() ? 'dark' : 'light'))
let listening = false

export function useTheme() {
  if (!listening) {
    listening = true
    apply(theme.value)
    window.matchMedia?.('(prefers-color-scheme: dark)').addEventListener('change', (e) => {
      if (!stored()) apply(e.matches ? 'dark' : 'light')
    })
  }

  function toggle() {
    const next: Theme = theme.value === 'dark' ? 'light' : 'dark'
    try {
      localStorage.setItem(THEME_KEY, next)
    } catch {
      // Not remembered, but still switched for this visit
    }
    apply(next)
  }

  return { theme: readonly(theme), toggle }
}
