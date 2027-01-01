<template>
  <div class="ui-auto-form">
    <div class="uaf-header">
      <div class="uaf-title">
        <CompassOutlined class="uaf-title-icon" />
        <span>AI 浏览器自动化</span>
      </div>
      <Button type="link" size="small" class="uaf-collapse-btn" @click="handleCollapse">收起</Button>
    </div>

    <Form ref="formRef" :model="form" :rules="rules" layout="vertical" class="uaf-body">
      <FormItem label="指定网址" name="startUrl">
        <Input
          v-model:value="form.startUrl"
          allow-clear
          placeholder="请输入 http:// 或 https:// 开头的完整页面地址"
          :disabled="submitting"
          @press-enter="handleSubmit"
        />
      </FormItem>
      <Row :gutter="12">
        <Col :span="12">
          <FormItem label="运行环境（可选）" name="environmentId">
            <Select
              v-model:value="form.environmentId"
              allow-clear
              placeholder="选择运行环境（可不选）"
              :options="envOptions"
              :disabled="submitting"
            />
          </FormItem>
        </Col>
        <Col :span="12">
          <FormItem label="登录认证场景（可选）" name="authSceneId">
            <Select
              v-model:value="form.authSceneId"
              allow-clear
              show-search
              option-filter-prop="label"
              placeholder="需要登录时选择认证场景"
              :options="authSceneOptions"
              :disabled="submitting"
            />
          </FormItem>
        </Col>
      </Row>
      <FormItem label="操作步骤描述" name="goal" class="uaf-goal-item">
        <TextArea
          v-model:value="form.goal"
          :auto-size="{ minRows: 3, maxRows: 5 }"
          :maxlength="1000"
          show-count
          placeholder="写清要做什么操作、看到什么算成功，例如：点击“新建客户”，填写姓名“测试客户A”并保存；验证页面出现“客户创建成功”"
          :disabled="submitting"
        />
      </FormItem>
    </Form>

    <div class="uaf-footer">
      <TypographyText type="secondary" class="uaf-tip">提交后将通过浏览器探索生成 UI 步骤草稿</TypographyText>
      <Space :size="8">
        <Button :disabled="submitting" @click="handleCollapse">收起</Button>
        <Button type="primary" :loading="submitting" :disabled="submitting" @click="handleSubmit">
          开始探索
        </Button>
      </Space>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { Button, Col, Form, FormItem, Input, Row, Select, Space, TextArea, TypographyText } from 'antdv-next';
import { CompassOutlined } from '@ant-design/icons-vue';
import { getEnvList } from '@/api/MyApi/environment';
import { getAllSceneList } from '@/api/MyApi/scene';
import { useProjectStore } from '@/store';
import useTeamStore from '@/store/modules/team';

defineOptions({ name: 'UiAutomationForm' });

const props = withDefaults(defineProps<{
  initialValues?: Partial<AiBrowserStartParams>;
  submitting?: boolean;
}>(), {
  initialValues: () => ({}),
  submitting: false,
});

const emit = defineEmits<{
  submit: [params: UiAutomationSubmitParams];
  collapse: [values: AiBrowserStartParams];
}>();

const projectStore = useProjectStore();
const teamStore = useTeamStore();

const formRef = ref();
const form = reactive<AiBrowserStartParams>({
  startUrl: props.initialValues.startUrl || '',
  goal: props.initialValues.goal || '',
  environmentId: props.initialValues.environmentId,
  authSceneId: props.initialValues.authSceneId,
});

const rules: Record<string, any> = {
  startUrl: [{
    validator: (_rule: any, value: string) => {
      const v = (value || '').trim();
      if (!v) return Promise.reject(new Error('请输入指定网址'));
      if (!/^https?:\/\/\S+$/i.test(v)) return Promise.reject(new Error('请输入以 http:// 或 https:// 开头的完整网址'));
      return Promise.resolve();
    },
    trigger: ['blur', 'change'],
  }],
  goal: [{
    validator: (_rule: any, value: string) => {
      if (!(value || '').trim()) return Promise.reject(new Error('请输入操作步骤描述'));
      return Promise.resolve();
    },
    trigger: ['blur', 'change'],
  }],
};

const envList = ref<any[]>([]);
const sceneTree = ref<any[]>([]);

const envOptions = computed(() => (envList.value || []).map((env: any) => ({
  value: Number(env.id),
  label: env.envName || env.name || String(env.id),
})));

const authSceneOptions = computed(() => {
  const out: { value: number; label: string }[] = [];
  const walk = (nodes: any[]) => {
    for (const n of nodes || []) {
      if (n.sceneType === 'SCENE' && n.sceneCategory !== 'API') {
        out.push({ value: Number(n.id), label: n.name });
      }
      if (n.children?.length) walk(n.children);
    }
  };
  walk(sceneTree.value || []);
  return out;
});

async function loadResourceLists() {
  const pid = Number(projectStore.getProjectId || 0);
  const tasks: Promise<any>[] = [];
  if (teamStore.getTeamId) {
    tasks.push(getEnvList(Number(teamStore.getTeamId)).then((r: any) => { envList.value = r?.data || []; }).catch(() => {}));
  }
  if (pid) {
    tasks.push(getAllSceneList(String(pid), 'UI').then((r: any) => { sceneTree.value = r?.data || []; }).catch(() => {}));
  }
  await Promise.allSettled(tasks);
}

onMounted(loadResourceLists);
watch(() => projectStore.getProjectId, () => {
  form.authSceneId = undefined;
  loadResourceLists();
});

const currentValues = (): AiBrowserStartParams => ({
  startUrl: form.startUrl.trim(),
  goal: form.goal.trim(),
  environmentId: form.environmentId || undefined,
  authSceneId: form.authSceneId || undefined,
});

const handleCollapse = () => {
  emit('collapse', currentValues());
};

const handleSubmit = async () => {
  if (props.submitting) return;
  try {
    await formRef.value?.validate();
  } catch {
    return;
  }
  const params = currentValues();
  emit('submit', {
    ...params,
    environmentName: params.environmentId != null
      ? envOptions.value.find((o) => o.value === params.environmentId)?.label
      : undefined,
    authSceneName: params.authSceneId != null
      ? authSceneOptions.value.find((o) => o.value === params.authSceneId)?.label
      : undefined,
  });
};
</script>

<script lang="ts">
import type { AiBrowserStartParams } from '@/views/scene/component/useAiBrowserDraft';

export interface UiAutomationSubmitParams extends AiBrowserStartParams {
  environmentName?: string;
  authSceneName?: string;
}
</script>

<style scoped>
.ui-auto-form {
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  box-shadow: var(--ant-box-shadow-tertiary);
  padding: 10px 12px 10px;
}
.uaf-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}
.uaf-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ant-color-text);
}
.uaf-title-icon { color: var(--ant-color-primary); }
.uaf-collapse-btn { padding: 0 4px; height: auto; }
.uaf-body :deep(.ant-form-item) { margin-bottom: 8px; }
.uaf-body :deep(.ant-form-item-label > label) { font-size: 12px; }
.uaf-goal-item { margin-bottom: 4px !important; }
.uaf-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 2px;
}
.uaf-tip {
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
