import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ClaimDocuments from '../ClaimDocuments.vue'

type Reply = { status: number; body?: unknown }

/** Answers each fetch call with the next reply in order, and records the calls. */
function fetchSequence(...replies: Reply[]) {
  const queue = [...replies]
  return vi.fn<(url: string, init?: RequestInit) => Promise<unknown>>().mockImplementation(() => {
    const reply = queue.shift() ?? { status: 500 }
    return Promise.resolve({
      ok: reply.status < 400,
      status: reply.status,
      json: () => Promise.resolve(reply.body ?? {}),
    })
  })
}

async function pick(wrapper: ReturnType<typeof mount>, file: File) {
  const input = wrapper.get('[data-test="file-input"]')
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
  await flushPromises()
}

const mountDocs = () =>
  mount(ClaimDocuments, { props: { claimId: 'c1', documents: [], canUpload: true } })

describe('ClaimDocuments', () => {
  beforeEach(() => {
    vi.unstubAllGlobals()
    setActivePinia(createPinia())
  })

  it('refuses a file type that is not allowed without contacting the server', async () => {
    const fetch = fetchSequence()
    vi.stubGlobal('fetch', fetch)
    const wrapper = mountDocs()

    await pick(wrapper, new File(['MZ'], 'setup.exe', { type: 'application/x-msdownload' }))

    expect(wrapper.get('[data-test="upload-status"]').text()).toContain('only PDF, PNG or JPEG')
    expect(fetch).not.toHaveBeenCalled()
  })

  it('requests a link, uploads straight to storage, then confirms', async () => {
    const added = {
      id: 'a1',
      fileName: 'receipt.pdf',
      contentType: 'application/pdf',
      sizeBytes: 9,
    }
    const fetch = fetchSequence(
      {
        status: 201,
        body: {
          attachmentId: 'a1',
          url: 'https://storage.example/put',
          headers: { 'content-type': 'application/pdf' },
        },
      },
      { status: 200 },
      { status: 200, body: added },
    )
    vi.stubGlobal('fetch', fetch)
    const wrapper = mountDocs()

    await pick(wrapper, new File(['%PDF-1.7'], 'receipt.pdf', { type: 'application/pdf' }))

    const urls = fetch.mock.calls.map(([url]) => url)
    expect(urls).toEqual([
      '/api/claims/c1/attachments',
      'https://storage.example/put',
      '/api/claims/c1/attachments/a1/complete',
    ])
    expect(fetch.mock.calls[1]![1]).toMatchObject({
      method: 'PUT',
      headers: { 'content-type': 'application/pdf' },
    })
    expect(wrapper.emitted('uploaded')?.[0]).toEqual([added])
    expect(wrapper.get('[data-test="upload-status"]').text()).toContain('receipt.pdf: added')
  })

  it("shows the server's reason when a file fails verification", async () => {
    vi.stubGlobal(
      'fetch',
      fetchSequence(
        {
          status: 201,
          body: { attachmentId: 'a1', url: 'https://storage.example/put', headers: {} },
        },
        { status: 200 },
        { status: 422, body: { detail: "This file isn't a real PDF, so it was removed" } },
      ),
    )
    const wrapper = mountDocs()

    await pick(wrapper, new File(['MZ'], 'invoice.pdf', { type: 'application/pdf' }))

    expect(wrapper.get('[data-test="upload-status"]').text()).toContain("isn't a real PDF")
    expect(wrapper.emitted('uploaded')).toBeUndefined()
  })
})
