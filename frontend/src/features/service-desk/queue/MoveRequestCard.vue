<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useMoveDestinations, type ServiceRequest } from '@/features/service-desk/request'
import {
  cardClass,
  inputClass,
  primaryButtonClass,
  secondaryButtonClass,
} from '@/shared/ui/classes'

const props = defineProps<{ request: ServiceRequest; failed: boolean }>()
const emit = defineEmits<{ move: [destination: { itServiceKey: string; requestTypeId: string }] }>()

const { t } = useI18n()
const opened = ref(false)
const itServiceKey = ref('')
const requestTypeId = ref('')
const destinations = useMoveDestinations(() => props.request.key, opened)
const requestTypes = computed(
  () =>
    (destinations.data.value ?? []).find((destination) => destination.key === itServiceKey.value)
      ?.requestTypes ?? [],
)

watch(itServiceKey, () => {
  requestTypeId.value = requestTypes.value.length === 1 ? (requestTypes.value[0]?.id ?? '') : ''
})

function submit() {
  emit('move', { itServiceKey: itServiceKey.value, requestTypeId: requestTypeId.value })
}
</script>

<template>
  <section :class="[cardClass, 'space-y-3 p-5']" :aria-label="t('queue.move.title')">
    <div class="flex items-center justify-between gap-2">
      <h2 class="text-sm font-semibold">{{ t('queue.move.title') }}</h2>
      <button v-if="!opened" type="button" :class="secondaryButtonClass" @click="opened = true">
        {{ t('queue.move.open') }}
      </button>
    </div>
    <p class="text-xs text-slate-500 dark:text-slate-400">{{ t('queue.move.lead') }}</p>
    <form v-if="opened" class="space-y-3" @submit.prevent="submit">
      <p v-if="destinations.data.value?.length === 0" class="text-sm text-slate-500">
        {{ t('queue.move.none') }}
      </p>
      <template v-else>
        <div>
          <label for="move-service" class="text-sm font-medium">{{
            t('queue.move.service')
          }}</label>
          <select id="move-service" v-model="itServiceKey" :class="inputClass" required>
            <option value="" disabled>{{ t('queue.move.pick') }}</option>
            <option
              v-for="destination in destinations.data.value ?? []"
              :key="destination.key"
              :value="destination.key"
            >
              {{ destination.name }}
            </option>
          </select>
        </div>
        <div>
          <label for="move-type" class="text-sm font-medium">{{
            t('queue.move.requestType')
          }}</label>
          <select
            id="move-type"
            v-model="requestTypeId"
            :class="inputClass"
            :disabled="itServiceKey === ''"
            required
          >
            <option value="" disabled>{{ t('queue.move.pick') }}</option>
            <option v-for="type in requestTypes" :key="type.id" :value="type.id">
              {{ type.name }}
            </option>
          </select>
        </div>
        <p class="text-xs text-slate-500 dark:text-slate-400">{{ t('queue.move.effect') }}</p>
        <div class="flex gap-2">
          <button type="submit" :class="primaryButtonClass" :disabled="requestTypeId === ''">
            {{ t('queue.move.submit') }}
          </button>
          <button type="button" :class="secondaryButtonClass" @click="opened = false">
            {{ t('queue.move.cancel') }}
          </button>
        </div>
      </template>
    </form>
    <p v-if="failed" role="alert" class="text-sm text-red-600">
      {{ t('queue.move.failed') }}
    </p>
  </section>
</template>
