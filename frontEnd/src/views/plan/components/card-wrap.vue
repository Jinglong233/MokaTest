<template>
  <div class="card-wrap">
    <Card v-if="loading" variant="borderless" hoverable>
      <slot name="skeleton"></slot>
    </Card>
    <Card v-else variant="borderless" hoverable class="plan-item-card">
      <div class="plan-card-header">
        <Avatar v-if="icon" :size="32" class="plan-icon">
          <FunnelOutline/>
        </Avatar>
        <div class="plan-title-wrap">
          <TypographyText class="plan-title" :ellipsis="{ tooltip: true }">
            {{ title }}
          </TypographyText>
          <Tag :color="taskType === TaskType.TIMING ? 'blue' : 'orange'">
            {{ taskTypeDesc }}
          </Tag>
        </div>
        <Switch
            v-if="taskType === TaskType.TIMING"
            v-model:checked="isActiveValue"
            size="small"
            @change="handleActivePlan"
        />
      </div>

      <div class="plan-card-body">
        <div v-if="description" class="plan-desc">{{ description }}</div>
        <div class="plan-meta">
          <div class="meta-item">
            <span class="meta-label">执行类型</span>
            <span class="meta-value">{{ executionTypeDesc || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">状态</span>
            <span class="meta-value">{{ statusDesc || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">{{ taskType === TaskType.TIMING ? '执行频率' : '更新时间' }}</span>
            <span class="meta-value">{{ frequencyText }}</span>
          </div>
        </div>
      </div>

      <template #actions>
        <div class="plan-card-actions">
          <Space :size="8">
            <Button size="small" @click="editPlan">
              <template #icon>
                <CreateOutline/>
              </template>
              编辑
            </Button>
            <Button size="small" danger @click.stop="handleDeletePlan">
              <template #icon>
                <TrashOutline/>
              </template>
              删除
            </Button>
          </Space>
        </div>
      </template>
    </Card>
  </div>
</template>

<script lang="ts" setup>
import {computed, ref} from 'vue';
import {useRouter} from "vue-router";
import {CreateOutline, FunnelOutline, TrashOutline} from '@vicons/ionicons5';
import {App, Avatar, Button, Card, Space, Switch, Tag, TypographyText} from 'antdv-next';
import {deletePlan} from "@/api/MyApi/plan";
import {activeTask, cancelTask} from "@/api/MyApi/task";
import {TaskType} from "@/types/enum/task/TaskType";
import {parseCronToChinese} from '@/utils/cronParser';

const props = defineProps({
  taskType: { type: String, default: '' },
  loading: { type: Boolean, default: false },
  title: { type: String, default: '' },
  updateTime: { type: String, default: '' },
  icon: { type: String, default: '' },
  planId: { type: null, default: null },
  planName: { type: String, default: '' },
  isActive: { type: Number, default: 0 },
  expires: { type: Boolean, default: false },
  description: { type: String, default: '' },
  taskTypeDesc: { type: String, default: '' },
  executionTypeDesc: { type: String, default: '' },
  cronExpression: { type: String, default: '' },
  statusDesc: { type: String, default: '' },
});

const router = useRouter();
const {message, modal} = App.useApp();
const isActiveValue = ref(props.isActive === 1);

const emits = defineEmits(['reloadPlanList']);

const frequencyText = computed(() => {
  if (props.taskType === TaskType.TIMING) {
    return props.cronExpression ? parseCronToChinese(props.cronExpression) : '未配置';
  }
  return props.updateTime || '-';
});

const handleDeletePlan = () => {
  modal.confirm({
    title: "删除确认",
    content: `确认删除任务【${props.planName}】吗？`,
    cancelText: "取消",
    okText: "确认",
    onOk: async () => {
      const res = await deletePlan(props.planId);
      if (res.data === true) {
        message.success("删除成功");
        emits('reloadPlanList');
      } else {
        message.error("删除失败");
      }
    },
  });
};

const editPlan = () => {
  router.push({
    name: 'PlanDetail',
    params: { planId: props.planId },
  });
};

const handleActivePlan = async (value: boolean) => {
  const api = value ? activeTask : cancelTask;
  const successMsg = value ? '任务已激活' : '任务已停止';
  try {
    const result = await api(props.planId);
    if (result.data) {
      message.success({ content: successMsg, duration: 1 });
    } else {
      message.error({ content: result.message || '操作失败', duration: 1 });
    }
    emits('reloadPlanList');
  } catch (e) {
    message.error({ content: '操作失败', duration: 1 });
  }
};
</script>

<style scoped lang="less">
.card-wrap {
  height: 100%;
  transition: all 0.3s;

  &:hover {
    transform: translateY(-4px);
  }
}

.plan-item-card {
  height: 100%;
  border: 1px solid #e5e6eb;
  border-radius: 8px;

  :deep(.ant-card-body) {
    padding: 16px;
  }
}

.plan-card-header {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 12px;
}

.plan-icon {
  flex-shrink: 0;
  background: linear-gradient(135deg, #626aea 0%, #8b5cf6 100%);
  color: #fff;
}

.plan-title-wrap {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.plan-title {
  font-size: 15px;
  font-weight: 600;
  color: #1d2129;
}

.plan-desc {
  font-size: 13px;
  color: #4e5969;
  line-height: 1.5;
  margin-bottom: 12px;
  min-height: 20px;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.plan-meta {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.meta-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
}

.meta-label {
  color: #86909c;
}

.meta-value {
  color: #1d2129;
  font-weight: 500;
}

.plan-card-actions {
  display: flex;
  justify-content: flex-end;

  :deep(.ant-btn) {
    padding: 0 12px;
  }
}
</style>
