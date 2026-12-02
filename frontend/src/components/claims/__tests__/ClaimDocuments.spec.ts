import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ClaimDocuments from '../ClaimDocuments.vue'
import type { Attachment } from '@/api/claims'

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
      thumbnailUrl: null,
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

  describe('previews', () => {
    const doc = (overrides: Partial<Attachment>): Attachment => ({
      id: 'a1',
      fileName: 'kitchen.jpg',
      contentType: 'image/jpeg',
      sizeBytes: 2048,
      uploadedBy: 'Ana',
      uploadedAt: '2026-12-01T10:00:00Z',
      thumbnailUrl: 'https://storage.example/thumbnails/claims/c1/a1.jpg?sig',
      ...overrides,
    })
    const mountWith = (documents: Attachment[]) =>
      mount(ClaimDocuments, { props: { claimId: 'c1', documents, canUpload: false } })

    afterEach(() => vi.useRealTimers())

    it('shows a photo as its preview', () => {
      const img = mountWith([doc({})]).get('[data-test="thumbnail"]')

      expect(img.attributes('src')).toBe('https://storage.example/thumbnails/claims/c1/a1.jpg?sig')
      expect(img.attributes('alt')).toBe('Preview of kitchen.jpg')
    })

    it('shows an icon for documents without a preview', () => {
      const wrapper = mountWith([
        doc({ fileName: 'receipt.pdf', contentType: 'application/pdf', thumbnailUrl: null }),
      ])

      expect(wrapper.find('[data-test="thumbnail"]').exists()).toBe(false)
      expect(wrapper.get('[data-test="file-icon"]').text()).toBe('PDF')
    })

    it('retries a preview that is not ready yet, then settles on an icon', async () => {
      vi.useFakeTimers()
      const wrapper = mountWith([doc({})])

      for (let attempt = 0; attempt < 3; attempt++) {
        await wrapper.get('[data-test="thumbnail"]').trigger('error')
        await vi.advanceTimersByTimeAsync(2000)
        // Still trying: the image is back, asking for the preview again
        expect(wrapper.find('[data-test="thumbnail"]').exists()).toBe(true)
      }
      await wrapper.get('[data-test="thumbnail"]').trigger('error')

      expect(wrapper.find('[data-test="thumbnail"]').exists()).toBe(false)
      expect(wrapper.get('[data-test="file-icon"]').text()).toBe('JPEG')
    })
  })

  describe('removing', () => {
    const receipt: Attachment = {
      id: 'a1',
      fileName: 'receipt.pdf',
      contentType: 'application/pdf',
      sizeBytes: 2048,
      uploadedBy: 'Ana',
      uploadedAt: '2026-12-01T10:00:00Z',
      thumbnailUrl: null,
    }
    const mountWith = (canRemove: boolean) =>
      mount(ClaimDocuments, {
        props: { claimId: 'c1', documents: [receipt], canUpload: true, canRemove },
      })

    it('is only offered while the customer may still change the claim', () => {
      expect(mountWith(false).find('[data-test="remove"]').exists()).toBe(false)
      expect(mountWith(true).find('[data-test="remove"]').exists()).toBe(true)
    })

    it('asks first, then removes the document', async () => {
      const fetch = fetchSequence({ status: 204 })
      vi.stubGlobal('fetch', fetch)
      const wrapper = mountWith(true)

      await wrapper.get('[data-test="remove"]').trigger('click')
      expect(fetch).not.toHaveBeenCalled()
      await wrapper.get('[data-test="confirm-remove"]').trigger('click')
      await flushPromises()

      expect(fetch.mock.calls[0]![0]).toBe('/api/claims/c1/attachments/a1')
      expect(fetch.mock.calls[0]![1]).toMatchObject({ method: 'DELETE' })
      expect(wrapper.emitted('removed')?.[0]).toEqual(['a1'])
    })

    it("shows the server's reason when it can't be removed", async () => {
      vi.stubGlobal(
        'fetch',
        fetchSequence({
          status: 409,
          body: {
            detail:
              'Documents can be removed only before review starts, and this claim is in review',
          },
        }),
      )
      const wrapper = mountWith(true)

      await wrapper.get('[data-test="remove"]').trigger('click')
      await wrapper.get('[data-test="confirm-remove"]').trigger('click')
      await flushPromises()

      expect(wrapper.get('[data-test="doc-error"]').text()).toContain('this claim is in review')
      expect(wrapper.emitted('removed')).toBeUndefined()
    })
  })
})
