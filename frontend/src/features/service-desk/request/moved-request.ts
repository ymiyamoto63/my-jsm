import type { NavigationGuard } from 'vue-router'
import { currentKeyOf } from './api'

export function followMovedRequest(routeName: string): NavigationGuard {
  return async (to) => {
    const given = String(to.params.requestKey)
    const current = await currentKeyOf(given).catch(() => given)
    return current === given ? true : { name: routeName, params: { requestKey: current } }
  }
}
