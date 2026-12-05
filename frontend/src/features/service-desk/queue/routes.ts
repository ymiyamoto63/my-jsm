import type { RouteRecordRaw } from 'vue-router'
import { staffRoles } from '@/features/platform/auth'
import { followMovedRequest } from '@/features/service-desk/request'
import ChangeSchedulePage from './ChangeSchedulePage.vue'
import QueuePage from './QueuePage.vue'
import QueueRequestPage from './QueueRequestPage.vue'

export const queueRoutes: RouteRecordRaw[] = [
  {
    path: '/queue',
    name: 'queue',
    component: QueuePage,
    meta: { roles: staffRoles },
  },
  {
    path: '/changes',
    name: 'change-schedule',
    component: ChangeSchedulePage,
    meta: { roles: staffRoles },
  },
  {
    path: '/queue/:requestKey',
    name: 'queue-request',
    component: QueueRequestPage,
    props: true,
    meta: { roles: staffRoles },
    beforeEnter: followMovedRequest('queue-request'),
  },
]
