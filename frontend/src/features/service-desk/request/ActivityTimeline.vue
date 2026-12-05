<script setup lang="ts">
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { inputClass, primaryButtonClass, quietButtonClass } from '@/shared/ui/classes'
import { useDeleteComment, useEditComment, type Activity, type Actor } from './api'
import AttachmentLinks from './AttachmentLinks.vue'
import { formatDateTime } from './format'
import { segmentsOf } from './linkify'

interface CommentEditor {
  requestKey: string
  userId: string
  admin: boolean
}

const props = defineProps<{
  activities: Activity[]
  showRuleNames?: boolean
  editor?: CommentEditor
}>()

const { t } = useI18n()
const editComment = useEditComment(() => props.editor?.requestKey ?? '')
const deleteComment = useDeleteComment(() => props.editor?.requestKey ?? '')
const editingId = ref<string | null>(null)
const draft = ref('')
const deletingId = ref<string | null>(null)

function isAuthor(activity: Activity): boolean {
  return activity.actor.type === 'PERSON' && activity.actor.id === props.editor?.userId
}

function canDelete(activity: Activity): boolean {
  return isAuthor(activity) || props.editor?.admin === true
}

function startEditing(id: string, body: string) {
  editingId.value = id
  draft.value = body
  deletingId.value = null
}

function saveEdit(id: string) {
  editComment.mutate(
    { id, body: draft.value },
    {
      onSuccess: () => {
        editingId.value = null
      },
    },
  )
}

function confirmDelete(id: string) {
  deleteComment.mutate(id, {
    onSuccess: () => {
      deletingId.value = null
    },
  })
}

function nameOf(actor: Actor): string {
  if (actor.type === 'PERSON') {
    return actor.displayName
  }
  return props.showRuleNames
    ? t('request.activity.rule', { name: actor.name })
    : t('request.activity.support')
}

function describe(activity: Activity): string {
  const actor =
    activity.actor.type === 'PERSON'
      ? t('request.activity.person', { name: activity.actor.displayName })
      : nameOf(activity.actor)
  const change = activity.change
  switch (change.type) {
    case 'STATUS_CHANGED':
      return t('request.activity.statusChanged', {
        actor,
        from: change.from.name,
        to: change.to.name,
      })
    case 'ASSIGNEE_CHANGED':
      return change.to === null
        ? t('request.activity.unassigned', { actor })
        : t('request.activity.assigned', { actor, to: change.to.displayName })
    case 'PRIORITY_CHANGED':
      return t('request.activity.priorityChanged', {
        actor,
        from: t(`request.priority.${change.from}`),
        to: t(`request.priority.${change.to}`),
      })
    case 'LABELS_CHANGED':
      return change.to.length === 0
        ? t('request.activity.labelsCleared', { actor })
        : t('request.activity.labelsChanged', { actor, to: change.to.join(', ') })
    case 'APPROVAL_DECIDED':
      return t(`request.activity.${change.decision === 'APPROVED' ? 'approved' : 'declined'}`, {
        actor,
      })
    case 'PROBLEM_LINKED':
      return change.to === null
        ? t('request.activity.problemUnlinked', { actor, from: change.from ?? '' })
        : t('request.activity.problemLinked', { actor, to: change.to })
    case 'CHANGE_PLANNED':
      return t('request.activity.changePlanned', {
        actor,
        risk: t(`request.risk.${change.risk}`),
      })
    case 'TEAM_CHANGED':
      return change.to === null
        ? t('request.activity.teamCleared', { actor, from: change.from ?? '' })
        : t('request.activity.teamChanged', { actor, to: change.to })
    case 'MOVED':
      return t('request.activity.moved', {
        actor,
        from: change.fromItService,
        to: change.toItService,
        oldKey: change.from,
      })
    case 'COMMENTED':
      return ''
  }
}
</script>

<template>
  <p v-if="activities.length === 0" class="text-sm text-slate-500 dark:text-slate-400">
    {{ t('request.activity.empty') }}
  </p>
  <ol v-else class="space-y-4">
    <li v-for="(activity, index) in activities" :key="index">
      <article
        v-if="activity.change.type === 'COMMENTED'"
        :class="[
          'rounded-xl border px-4 py-3',
          activity.change.internal
            ? 'border-amber-200 bg-amber-50 dark:border-amber-500/30 dark:bg-amber-500/10'
            : 'border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900',
        ]"
      >
        <header class="flex flex-wrap items-baseline gap-x-2 text-sm">
          <span class="font-medium">{{ nameOf(activity.actor) }}</span>
          <span
            v-if="activity.actor.type === 'RULE'"
            class="rounded-full bg-violet-100 px-2 py-0.5 text-xs font-medium text-violet-800 dark:bg-violet-500/20 dark:text-violet-200"
          >
            {{ t('request.activity.automated') }}
          </span>
          <span
            v-if="activity.change.internal"
            class="rounded-full bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-800 dark:bg-amber-500/20 dark:text-amber-200"
          >
            {{ t('request.activity.internal') }}
          </span>
          <time :datetime="activity.at" class="text-xs text-slate-500">
            {{ formatDateTime(activity.at) }}
          </time>
          <span
            v-if="activity.change.editedAt !== null && !activity.change.deleted"
            class="text-xs text-slate-500"
            :title="formatDateTime(activity.change.editedAt)"
          >
            {{ t('request.activity.edited') }}
          </span>
          <span
            v-if="editor && !activity.change.deleted && editingId !== activity.change.id"
            class="ml-auto flex gap-1"
          >
            <button
              v-if="isAuthor(activity)"
              type="button"
              :class="quietButtonClass"
              @click="startEditing(activity.change.id, activity.change.body)"
            >
              {{ t('request.activity.edit') }}
            </button>
            <button
              v-if="canDelete(activity) && deletingId !== activity.change.id"
              type="button"
              :class="quietButtonClass"
              @click="deletingId = activity.change.id"
            >
              {{ t('request.activity.delete') }}
            </button>
            <button
              v-if="deletingId === activity.change.id"
              type="button"
              :class="[quietButtonClass, 'text-red-700 dark:text-red-300']"
              :disabled="deleteComment.isPending.value"
              @click="confirmDelete(activity.change.id)"
            >
              {{ t('request.activity.confirmDelete') }}
            </button>
          </span>
        </header>
        <p
          v-if="activity.change.deleted"
          class="mt-1.5 text-sm text-slate-500 italic dark:text-slate-400"
        >
          {{ t('request.activity.deleted') }}
        </p>
        <form
          v-else-if="editingId === activity.change.id"
          class="mt-2 space-y-2"
          @submit.prevent="saveEdit(activity.change.id)"
        >
          <textarea
            v-model="draft"
            rows="4"
            :aria-label="t('request.activity.editLabel')"
            :class="inputClass"
          />
          <div class="flex gap-2">
            <button
              type="submit"
              :class="primaryButtonClass"
              :disabled="editComment.isPending.value || draft.trim() === ''"
            >
              {{ t('request.activity.save') }}
            </button>
            <button type="button" :class="quietButtonClass" @click="editingId = null">
              {{ t('request.activity.cancel') }}
            </button>
          </div>
        </form>
        <p
          v-else-if="activity.change.body !== ''"
          class="mt-1.5 text-sm break-words whitespace-pre-wrap"
        >
          <template v-for="(segment, position) in segmentsOf(activity.change.body)" :key="position">
            <a
              v-if="segment.link"
              :href="segment.text"
              rel="noopener noreferrer"
              class="text-brand-600 underline hover:text-brand-700"
              >{{ segment.text }}</a><template v-else>{{ segment.text }}</template>
          </template>
        </p>
        <p
          v-if="activity.change.mentioned.length > 0"
          class="mt-1.5 text-xs text-slate-500 dark:text-slate-400"
        >
          {{
            t('request.activity.mentioned', {
              names: activity.change.mentioned.map((person) => person.displayName).join('、'),
            })
          }}
        </p>
        <AttachmentLinks :attachments="activity.change.attachments" class="mt-2" />
      </article>
      <p v-else class="flex flex-wrap gap-x-2 px-1 text-xs text-slate-500 dark:text-slate-400">
        <span>{{ describe(activity) }}</span>
        <time :datetime="activity.at">{{ formatDateTime(activity.at) }}</time>
      </p>
    </li>
  </ol>
</template>
