<template>
  <Modal
      :open="visible"
      :title="initialParams ? '重新探索浏览器场景' : 'AI 浏览器生成场景'"
      :width="680"
      :style="{ maxWidth: 'calc(100vw - 32px)' }"
      :mask-closable="true"
      :keyboard="true"
      @cancel="emit('update:visible', false)"
  >
    <Alert
        :type="initialParams ? 'warning' : 'info'"
        show-icon
        style="margin-bottom: 16px"
        :message="initialParams ? '开始新探索将替换当前工作台中的草稿（当前未保存的步骤修改会丢失）。' : '提交后弹窗会关闭，AI 探索进度与结果直接显示在右侧场景主区域；生成草稿后可在原生步骤抽屉中编辑并由平台 Java 引擎验证。'"
    />
    <Form layout="vertical">
      <FormItem label="起始页面 URL" required>
        <Input v-model:value="form.startUrl" placeholder="例如 http://127.0.0.1:18765/index.html 或你的测试环境地址" allow-clear />
      </FormItem>
      <Row :gutter="16">
        <Col :span="12">
          <FormItem label="运行环境（可选，用于变量与保存后场景环境）">
            <Select v-model:value="form.environmentId" allow-clear placeholder="选择运行环境（可不选）" style="width: 100%">
              <SelectOption v-for="env in envList || []" :key="env.id" :value="env.id">{{ env.envName || env.name }}</SelectOption>
            </Select>
          </FormItem>
        </Col>
        <Col :span="12">
          <FormItem label="登录认证场景（可选，需要登录时选择）">
            <Select v-model:value="form.authSceneId" allow-clear show-search option-filter-prop="label" placeholder="选择已有的登录认证场景（可不选）" style="width: 100%">
              <SelectOption v-for="s in authSceneOptions" :key="s.id" :value="s.id" :label="s.name">{{ s.name }}</SelectOption>
            </Select>
          </FormItem>
        </Col>
      </Row>
      <FormItem label="测试目标（写清要做什么操作、看到什么算成功）" required>
        <TextArea
            v-model:value="form.goal"
            :auto-size="{ minRows: 4, maxRows: 7 }"
            :maxlength="1000"
            show-count
            placeholder="例如：点击“新建客户”，在客户姓名填写“测试客户A”，密码填写“Test123456”（密码字段），等级选 VIP，点击保存；验证页面出现“客户创建成功”且 URL 包含 created="
        />
      </FormItem>
      <TypographyText type="secondary" style="font-size: 12px">
        提示：本地有头 Playwright MCP 服务需已启动（默认 http://127.0.0.1:18931）。若配置了有头模式，探索时桌面会弹出浏览器窗口实时操作。
      </TypographyText>
    </Form>

    <template #footer>
      <Button @click="emit('update:visible', false)">取消</Button>
      <Button type="primary" :loading="starting" :disabled="!canStart" @click="handleStart">{{ initialParams ? '开始重新探索' : '开始浏览器探索' }}</Button>
    </template>
  </Modal>
</template>

<script lang="ts" setup>
import {computed, ref, watch} from 'vue';
import {Alert, Button, Col, Form, FormItem, Input, Modal, Row, Select, SelectOption, TextArea, TypographyText} from 'antdv-next';
import type {AiBrowserStartParams} from './useAiBrowserDraft';

const props = defineProps<{
  visible: boolean;
  envList?: any[];
  sceneTree?: any[];
  defaultParentId?: number;
  initialParams?: Partial<AiBrowserStartParams> | null;
  starting?: boolean;
}>();

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'start', params: AiBrowserStartParams): void;
}>();

const form = ref<AiBrowserStartParams>({
  startUrl: '',
  goal: '',
  environmentId: undefined,
  authSceneId: undefined,
});

const canStart = computed(() =>
    /^https?:\/\/.+/.test(form.value.startUrl?.trim() || '') && !!form.value.goal?.trim());

watch(() => props.visible, (v) => {
  if (!v) return;
  form.value = {
    startUrl: props.initialParams?.startUrl || localStorage.getItem('moka_ai_browser_last_url') || 'http://127.0.0.1:18765/index.html',
    goal: props.initialParams?.goal || '',
    environmentId: props.initialParams?.environmentId,
    authSceneId: props.initialParams?.authSceneId,
  };
});

const authSceneOptions = computed(() => {
  const out: { id: number; name: string }[] = [];
  const walk = (nodes: any[]) => {
    for (const n of nodes || []) {
      if (n.sceneType === 'SCENE' && n.sceneCategory !== 'API') out.push({id: Number(n.id), name: n.name});
      if (n.children?.length) walk(n.children);
    }
  };
  walk(props.sceneTree || []);
  return out;
});

const handleStart = () => {
  if (!canStart.value) return;
  emit('start', {
    startUrl: form.value.startUrl.trim(),
    goal: form.value.goal.trim(),
    environmentId: form.value.environmentId || undefined,
    authSceneId: form.value.authSceneId || undefined,
  });
};
</script>
