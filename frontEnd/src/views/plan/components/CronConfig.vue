<template>
  <div class="cron-config">
    <!-- 执行频率 -->
    <div class="cron-field">
      <div class="field-label">
        执行频率
        <Tooltip placement="top">
          <template #title>
            <div style="max-width: 360px; line-height: 1.7;">
              <div><strong>标准格式：</strong>秒 分 时 日 月 星期</div>
              <div style="margin-top: 6px;">
                「*」任意值；「?」不指定（仅日/星期）；「-」范围（如 1-5）；「,」列表（如 1,3,5）；「/」增量（如 */2 每 2 个单位）
              </div>
              <div style="margin-top: 6px;">
                示例：每秒「* * * * * *」；每天 00:00「0 0 0 * * *」；每 2 小时「0 0 */2 * * *」；周一到周五 09:00「0 0 9 ? * 1-5」
              </div>
            </div>
          </template>
          <IconExclamationCircle class="cron-format-icon"/>
        </Tooltip>
      </div>
      <div class="field-controls">
        <RadioGroup v-model:value="frequency">
          <RadioButton value="second">每秒</RadioButton>
          <RadioButton value="minute">每分钟</RadioButton>
          <RadioButton value="hourly">每小时</RadioButton>
          <RadioButton value="daily">每天</RadioButton>
          <RadioButton value="weekly">每周</RadioButton>
          <RadioButton value="monthly">每月</RadioButton>
        </RadioGroup>
      </div>
    </div>

    <!-- 每分钟 -->
    <div v-if="frequency === 'minute'" class="cron-field">
      <div class="field-label">执行时间</div>
      <div class="field-controls">
        <span class="control-text">每分钟的第</span>
        <InputNumber v-model:value="config.second" :min="0" :max="59" addon-after="秒" style="width: 150px"/>
        <span class="control-text">执行</span>
      </div>
    </div>

    <!-- 每小时 -->
    <div v-else-if="frequency === 'hourly'" class="cron-field">
      <div class="field-label">执行时间</div>
      <div class="field-controls">
        <span class="control-text">每小时的第</span>
        <InputNumber v-model:value="config.minute" :min="0" :max="59" addon-after="分" style="width: 150px"/>
        <span class="control-text">执行</span>
      </div>
    </div>

    <!-- 每天 -->
    <div v-else-if="frequency === 'daily'" class="cron-field">
      <div class="field-label">执行时间</div>
      <div class="field-controls">
        <TimePicker v-model:value="timeValue" format="HH:mm" placeholder="选择时间" :allow-clear="false" style="width: 160px"/>
      </div>
    </div>

    <!-- 每周 -->
    <template v-else-if="frequency === 'weekly'">
      <div class="cron-field">
        <div class="field-label">星期</div>
        <div class="field-controls">
          <CheckboxGroup v-model:value="config.daysOfWeek">
            <div class="weekday-group">
              <Checkbox v-for="day in weekdayOptions" :key="day.value" :value="day.value"
                        :disabled="config.daysOfWeek.length === 1 && config.daysOfWeek.includes(day.value)">
                {{ day.label }}
              </Checkbox>
            </div>
          </CheckboxGroup>
        </div>
      </div>
      <div class="cron-field">
        <div class="field-label">执行时间</div>
        <div class="field-controls">
          <TimePicker v-model:value="timeValue" format="HH:mm" placeholder="选择时间" :allow-clear="false" style="width: 160px"/>
        </div>
      </div>
    </template>

    <!-- 每月 -->
    <template v-else-if="frequency === 'monthly'">
      <div class="cron-field">
        <div class="field-label">日期</div>
        <div class="field-controls">
          <Select v-model:value="config.dayOfMonth" :options="dayOptions" placeholder="选择日期" style="width: 160px"/>
        </div>
      </div>
      <div class="cron-field">
        <div class="field-label">执行时间</div>
        <div class="field-controls">
          <TimePicker v-model:value="timeValue" format="HH:mm" placeholder="选择时间" :allow-clear="false" style="width: 160px"/>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import {ref, computed, watch} from 'vue'
import dayjs, {type Dayjs} from 'dayjs'
import {Checkbox, CheckboxGroup, InputNumber, RadioButton, RadioGroup, Select, TimePicker, Tooltip} from 'antdv-next'
import {IconExclamationCircle} from '@/ui/icons'

// 类型定义
type Frequency = 'second' | 'minute' | 'hourly' | 'daily' | 'weekly' | 'monthly'

interface CronConfigData {
  second: number
  minute: number
  time: string
  daysOfWeek: string[]
  dayOfMonth: number
}

interface Props {
  modelValue?: string
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: '0 0 9 * * *'
})

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

// 响应式数据
const frequency = ref<Frequency>('daily')
const config = ref<CronConfigData>({
  second: 0,
  minute: 0,
  time: '09:00',
  daysOfWeek: ['1'],
  dayOfMonth: 1
})

const isUpdatingFromProp = ref(false)

// TimePicker 绑定 dayjs，与 config.time（HH:mm 字符串）互转
const timeValue = computed<Dayjs>({
  get: () => dayjs(`2000-01-01 ${config.value.time || '09:00'}`, 'YYYY-MM-DD HH:mm'),
  set: (d: Dayjs) => {
    if (d) config.value.time = d.format('HH:mm')
  },
})

const dayOptions = Array.from({ length: 31 }, (_, i) => ({
  label: `${i + 1} 号`,
  value: i + 1,
}))

// 星期选项按周一到周日展示；保持「至少选一天」：仅剩一天时该项不可取消
const weekdayOptions = [
  {label: '周一', value: '1'},
  {label: '周二', value: '2'},
  {label: '周三', value: '3'},
  {label: '周四', value: '4'},
  {label: '周五', value: '5'},
  {label: '周六', value: '6'},
  {label: '周日', value: '0'},
]

// 生成 Cron 表达式
const cronExpression = computed<string>(() => {
  switch (frequency.value) {
    case 'second':
      return '* * * * * *'

    case 'minute':
      return `${config.value.second} * * * * *`

    case 'hourly':
      return `0 ${config.value.minute} * * * *`

    case 'daily': {
      const [hour, minute] = config.value.time.split(':')
      return `0 ${minute} ${hour} * * *`
    }

    case 'weekly': {
      if (config.value.daysOfWeek.length === 0) return ''
      const [hour, minute] = config.value.time.split(':')
      const days = [...config.value.daysOfWeek].sort().join(',')
      return `0 ${minute} ${hour} * * ${days}`
    }

    case 'monthly': {
      const [hour, minute] = config.value.time.split(':')
      return `0 ${minute} ${hour} ${config.value.dayOfMonth} * *`
    }

    default:
      return '* * * * * *'
  }
})

const parseCronExpression = (cron: string): void => {
  const parts = cron.trim().split(/\s+/)
  if (parts.length !== 6) return

  const [second, minute, hour, dayOfMonth, month, dayOfWeek] = parts

  // 每秒：* * * * * *
  if (second === '*' && minute === '*' && hour === '*' && dayOfMonth === '*' && dayOfWeek === '*') {
    frequency.value = 'second'
    return
  }

  // 每分钟：30 * * * * * (第30秒执行)
  if (second !== '*' && minute === '*' && hour === '*' && dayOfMonth === '*' && dayOfWeek === '*') {
    frequency.value = 'minute'
    config.value.second = parseInt(second) || 0
    return
  }

  // 每小时：0 30 * * * * (第30分钟执行)
  if (second !== '*' && minute !== '*' && hour === '*' && dayOfMonth === '*' && dayOfWeek === '*') {
    frequency.value = 'hourly'
    config.value.minute = parseInt(minute) || 0
    return
  }

  // 每周：0 0 9 * * 1,3,5 (周一、三、五 9:00)
  if (dayOfWeek !== '*' && dayOfMonth === '*') {
    frequency.value = 'weekly'
    const h = parseInt(hour) || 0
    const m = parseInt(minute) || 0
    config.value.time = `${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}`
    config.value.daysOfWeek = dayOfWeek.split(',')
    return
  }

  // 每月：0 0 9 15 * * (每月15号 9:00)
  if (dayOfMonth !== '*' && dayOfWeek === '*') {
    frequency.value = 'monthly'
    const h = parseInt(hour) || 0
    const m = parseInt(minute) || 0
    config.value.time = `${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}`
    config.value.dayOfMonth = parseInt(dayOfMonth) || 1
    return
  }

  // 每天：0 0 9 * * * (每天 9:00)
  if (dayOfMonth === '*' && dayOfWeek === '*' && hour !== '*') {
    frequency.value = 'daily'
    const h = parseInt(hour) || 0
    const m = parseInt(minute) || 0
    config.value.time = `${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}`
    return
  }
}

watch(
    () => props.modelValue,
    (newValue) => {
      if (newValue && newValue !== cronExpression.value) {
        isUpdatingFromProp.value = true
        parseCronExpression(newValue)
        isUpdatingFromProp.value = false
      }
    },
    {immediate: true}
)

watch(cronExpression, (newValue) => {
  if (!isUpdatingFromProp.value) {
    emit('update:modelValue', newValue)
  }
})
</script>

<style scoped>
.cron-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
  width: 100%;
}

.cron-field {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.field-label {
  flex-shrink: 0;
  width: 84px;
  line-height: 32px;
  color: #4e5969;
  display: inline-flex;
  align-items: center;
}

.field-controls {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  min-height: 32px;
}

.control-text {
  color: #86909c;
}

.weekday-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  line-height: 32px;
}

.cron-format-icon {
  margin-left: 4px;
  color: #86909c;
  cursor: help;
  font-size: 14px;
  flex-shrink: 0;
}
</style>