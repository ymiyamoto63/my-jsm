import type { RouteRecordRaw } from 'vue-router'
import { followMovedRequest } from '@/features/service-desk/request'
import ApprovalsPage from './ApprovalsPage.vue'
import MyRequestsPage from './MyRequestsPage.vue'
import NewRequestPage from './NewRequestPage.vue'
import PortalHomePage from './PortalHomePage.vue'
import PortalItServicePage from './PortalItServicePage.vue'
import RequestPage from './RequestPage.vue'

export const portalRoutes: RouteRecordRaw[] = [
  { path: '/', name: 'home', component: PortalHomePage },
  {
    path: '/portal/:itServiceKey',
    name: 'portal-it-service',
    component: PortalItServicePage,
    props: true,
  },
  {
    path: '/portal/:itServiceKey/:requestTypeId',
    name: 'portal-new-request',
    component: NewRequestPage,
    props: true,
  },
  { path: '/requests', name: 'my-requests', component: MyRequestsPage },
  { path: '/approvals', name: 'approvals', component: ApprovalsPage },
  {
    path: '/requests/:requestKey',
    name: 'request',
    component: RequestPage,
    props: true,
    beforeEnter: followMovedRequest('request'),
  },
]
