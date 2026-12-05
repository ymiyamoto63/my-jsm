<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { RequestAssets } from '@/features/configuration/asset'
import { useCurrentUser } from '@/features/platform/auth'
import { ArticleFinder, CapturedArticles } from '@/features/self-service/knowledge'
import {
  ActivityTimeline,
  CommentComposer,
  isOpen,
  ParticipantsCard,
  RequestDetails,
  SatisfactionCard,
  useActivity,
  useMoveRequest,
  useRequest,
} from '@/features/service-desk/request'
import { ApproverCard } from '@/features/service-desk/approver'
import { ChangeRecordCard } from '@/features/itsm/change'
import { MajorIncidentCard } from '@/features/itsm/major-incident'
import { ProblemRecordCard } from '@/features/itsm/problem'
import { ReplyTemplateFinder } from '@/features/service-desk/reply-template'
import { RequestServices } from '@/features/configuration/service-catalog'
import { StaffFieldCard } from '@/features/service-desk/staff-field'
import { TasksCard } from '@/features/service-desk/task'
import { AssessmentCard } from '@/features/service-desk/triage'
import { RequestIntakeCard } from '@/features/configuration/contract'
import { WorkLogCard } from '@/features/analytics/work-log'
import QueryState from '@/shared/ui/QueryState.vue'
import ChangePlanCard from './ChangePlanCard.vue'
import IncidentList from './IncidentList.vue'
import LinksCard from './LinksCard.vue'
import ProblemPicker from './ProblemPicker.vue'
import MoveRequestCard from './MoveRequestCard.vue'
import RequestControls from './RequestControls.vue'
import { useQueue } from './api'
import { emptyFilter } from './queue-filter'

const props = defineProps<{ requestKey: string }>()

const { t } = useI18n()
const request = useRequest(() => props.requestKey)
const activity = useActivity(() => props.requestKey)
const user = useCurrentUser()
const router = useRouter()
const move = useMoveRequest(
  () => props.requestKey,
  (movedKey) => router.push({ name: 'queue-request', params: { requestKey: movedKey } }),
)
watch(
  () => props.requestKey,
  () => {
    move.reset()
  },
)
const composer = ref<InstanceType<typeof CommentComposer>>()
const changes = useQueue(() =>
  request.data.value?.workCategory === 'PROBLEM'
    ? {
        ...emptyFilter(),
        itServices: [request.data.value.itServiceKey],
        workCategories: ['CHANGE'],
      }
    : null,
)
const changeOptions = computed(() =>
  (changes.data.value ?? []).map((change) => ({
    key: change.key,
    label: `${change.key} ${change.summary}`,
  })),
)
</script>

<template>
  <section class="mx-auto max-w-7xl px-6 py-8">
    <RouterLink
      :to="{ name: 'queue' }"
      class="text-sm text-slate-500 hover:text-slate-700 dark:text-slate-400"
    >
      ← {{ t('queue.back') }}
    </RouterLink>

    <QueryState :queries="[request, activity]" :not-found="t('queue.notFound')">
      <p
        v-if="move.isPending.value || move.isSuccess.value"
        role="status"
        class="mt-6 text-sm text-slate-500"
      >
        {{ t('queue.move.moving') }}
      </p>
      <div
        v-else-if="request.data.value"
        class="mt-4 grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]"
      >
        <div class="space-y-6">
          <RequestDetails :request="request.data.value" show-reporter />
          <TasksCard
            :key="`tasks-${request.data.value.key}`"
            :request-key="request.data.value.key"
            :it-service-key="request.data.value.itServiceKey"
          />
          <section>
            <h2 class="mb-3 text-sm font-semibold">{{ t('request.activity.title') }}</h2>
            <ActivityTimeline
              v-if="activity.data.value"
              :activities="activity.data.value"
              show-rule-names
              :editor="
                user.data.value
                  ? {
                      requestKey,
                      userId: user.data.value.id,
                      admin: user.data.value.role === 'ADMIN',
                    }
                  : undefined
              "
            />
          </section>
          <CommentComposer ref="composer" :request-key="requestKey" author="staff" />
        </div>
        <div class="space-y-6">
          <RequestControls :request="request.data.value" />
          <AssessmentCard :key="`assessment-${requestKey}`" :request="request.data.value" />
          <RequestIntakeCard :request-key="requestKey" />
          <ApproverCard :request="request.data.value" />
          <MajorIncidentCard
            v-if="request.data.value.workCategory === 'INCIDENT'"
            :request="request.data.value"
          />
          <ProblemPicker
            v-if="request.data.value.workCategory === 'INCIDENT'"
            :request="request.data.value"
          />
          <ChangePlanCard
            v-if="request.data.value.workCategory === 'CHANGE'"
            :request="request.data.value"
          />
          <ChangeRecordCard
            v-if="request.data.value.workCategory === 'CHANGE'"
            :change-key="request.data.value.key"
            :resolved="!isOpen(request.data.value.status.category)"
          />
          <ProblemRecordCard
            v-if="request.data.value.workCategory === 'PROBLEM'"
            :problem-key="request.data.value.key"
            :changes="changeOptions"
          />
          <IncidentList
            v-if="request.data.value.workCategory === 'PROBLEM'"
            :problem-key="request.data.value.key"
          />
          <LinksCard :request="request.data.value" />
          <MoveRequestCard
            :key="`move-${request.data.value.key}`"
            :request="request.data.value"
            :failed="move.isError.value"
            @move="(destination) => move.mutate(destination)"
          />
          <ParticipantsCard
            v-if="user.data.value"
            :request="request.data.value"
            can-manage
            :viewer-id="user.data.value.id"
          />
          <SatisfactionCard
            v-if="!isOpen(request.data.value.status.category)"
            :request-key="request.data.value.key"
            :can-rate="false"
          />
          <StaffFieldCard :request-key="request.data.value.key" />
          <RequestAssets
            :key="`assets-${request.data.value.key}`"
            :request-key="request.data.value.key"
          />
          <RequestServices
            :key="`services-${request.data.value.key}`"
            :request-key="request.data.value.key"
          />
          <WorkLogCard
            :request-key="request.data.value.key"
            :it-service-key="request.data.value.itServiceKey"
          />
          <ReplyTemplateFinder
            :request-key="request.data.value.key"
            :it-service-key="request.data.value.itServiceKey"
            @pick="(body) => composer?.insert(body)"
          />
          <ArticleFinder
            :it-service-key="request.data.value.itServiceKey"
            @pick="(reference) => composer?.insert(reference)"
          />
          <CapturedArticles
            :key="`captured-${request.data.value.key}`"
            :request="request.data.value"
          />
        </div>
      </div>
    </QueryState>
  </section>
</template>
