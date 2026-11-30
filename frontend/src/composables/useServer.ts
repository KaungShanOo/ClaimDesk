import { readonly, ref } from 'vue'

// The demo backend runs on free hosting that sleeps when idle; waking it (host plus app start) takes 2-3 minutes.
// This pings it until it answers, so the UI can explain the wait instead of looking broken.

export type ServerStatus = 'checking' | 'waking' | 'ready' | 'down'

const SLOW_AFTER_MS = 2_500
const RETRY_EVERY_MS = 3_000
const REQUEST_TIMEOUT_MS = 15_000
const GIVE_UP_AFTER_MS = 300_000

// Module-level so every component shares one status and one wake-up loop
const status = ref<ServerStatus>('checking')
let wake: Promise<void> | null = null

const sleep = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms))

async function pingOnce(): Promise<boolean> {
  const controller = new AbortController()
  const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS)
  try {
    const res = await fetch('/api/ping', { signal: controller.signal })
    return res.ok
  } catch {
    return false
  } finally {
    clearTimeout(timeout)
  }
}

/** Starts (or joins) the wake-up loop; resolves once the server answers or we give up. */
function wakeServer(): Promise<void> {
  wake ??= (async () => {
    const started = Date.now()
    const slow = setTimeout(() => {
      if (status.value === 'checking') status.value = 'waking'
    }, SLOW_AFTER_MS)
    try {
      while (Date.now() - started < GIVE_UP_AFTER_MS) {
        if (await pingOnce()) {
          status.value = 'ready'
          return
        }
        status.value = 'waking'
        await sleep(RETRY_EVERY_MS)
      }
      status.value = 'down'
    } finally {
      clearTimeout(slow)
    }
  })()
  return wake
}

export function useServer() {
  return { status: readonly(status), wakeServer }
}

/** Test helper: forget the previous wake-up. */
export function resetServerStatus() {
  status.value = 'checking'
  wake = null
}
