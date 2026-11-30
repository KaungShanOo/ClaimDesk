<template>
  <section>
    <h2 class="font-semibold">Documents</h2>

    <ul
      v-if="documents.length"
      class="mt-4 divide-y divide-slate-100 rounded-lg border border-slate-200 bg-white"
    >
      <li
        v-for="doc in documents"
        :key="doc.id"
        class="flex items-center justify-between gap-4 px-4 py-3"
      >
        <div class="min-w-0">
          <p class="truncate text-sm font-medium" :title="doc.fileName">{{ doc.fileName }}</p>
          <p class="text-xs text-slate-500">
            {{ ALLOWED_FILE_TYPES[doc.contentType] ?? 'File' }} · {{ formatBytes(doc.sizeBytes) }} ·
            added by {{ doc.uploadedBy }} · {{ formatDate(doc.uploadedAt) }}
          </p>
        </div>
        <button
          type="button"
          class="shrink-0 rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium hover:border-sky-500"
          @click="download(doc)"
        >
          Download
        </button>
      </li>
    </ul>
    <p v-else class="mt-3 text-sm text-slate-500">No documents yet.</p>

    <div v-if="canUpload" class="mt-4">
      <label
        class="inline-flex cursor-pointer items-center rounded-lg bg-sky-600 px-4 py-2 text-sm font-semibold text-white hover:bg-sky-700"
      >
        Add documents
        <input
          type="file"
          multiple
          class="sr-only"
          accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg"
          data-test="file-input"
          @change="onFiles"
        />
      </label>
      <p class="mt-2 text-xs text-slate-500">
        PDF, PNG or JPEG, up to 10 MB each. Photos, receipts and reports help.
      </p>

      <ul v-if="uploads.length" class="mt-3 space-y-1 text-sm" data-test="upload-status">
        <li v-for="u in uploads" :key="u.key" :class="u.error ? 'text-red-600' : 'text-slate-600'">
          {{ u.name }}: {{ u.error ?? (u.done ? 'added' : 'uploading…') }}
        </li>
      </ul>
    </div>

    <p v-if="downloadError" class="mt-3 text-sm text-red-600" role="alert">{{ downloadError }}</p>
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import {
  ALLOWED_FILE_TYPES,
  MAX_FILE_BYTES,
  getDownloadLink,
  uploadDocument,
  type Attachment,
} from '@/api/claims'
import { ApiError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { formatBytes, formatDate } from '@/utils/format'

const props = defineProps<{ claimId: string; documents: Attachment[]; canUpload: boolean }>()
const emit = defineEmits<{ uploaded: [document: Attachment] }>()

interface UploadState {
  key: number
  name: string
  done: boolean
  error?: string
}

const auth = useAuthStore()
const uploads = ref<UploadState[]>([])
const downloadError = ref('')
let nextKey = 0

/** Checks the browser can do cheaply; the server checks everything again, including the file's real contents. */
function problemWith(file: File): string | undefined {
  if (!(file.type in ALLOWED_FILE_TYPES)) return 'only PDF, PNG or JPEG files can be added'
  if (file.size > MAX_FILE_BYTES) return 'larger than 10 MB'
  if (file.size === 0) return 'the file is empty'
}

async function onFiles(event: Event) {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files ?? [])
  input.value = '' // allow picking the same file again after an error
  // One at a time keeps the order predictable and the server's 10-document limit accurate
  for (const file of files) {
    uploads.value.push({ key: nextKey++, name: file.name, done: false, error: problemWith(file) })
    // Read it back through the reactive list so the updates below re-render
    const entry = uploads.value[uploads.value.length - 1]!
    if (entry.error) continue
    try {
      emit('uploaded', await uploadDocument(auth.token, props.claimId, file))
      entry.done = true
    } catch (e) {
      entry.error = e instanceof ApiError ? e.message : 'upload failed'
    }
  }
}

async function download(doc: Attachment) {
  downloadError.value = ''
  try {
    const { url } = await getDownloadLink(auth.token, props.claimId, doc.id)
    // The link is signed and expires in minutes, so fetch it at click time rather than rendering it
    window.location.assign(url)
  } catch (e) {
    downloadError.value = e instanceof ApiError ? e.message : 'Could not download this document.'
  }
}
</script>
