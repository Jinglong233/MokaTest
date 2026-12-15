<template>
  <div class="ai-config-page">
    <Breadcrumb :items="['menu.ai', 'menu.aiConfig']"/>
    <Card variant="borderless" class="config-card">
      <div class="page-header">
        <h3 style="margin: 0">AI 模型配置</h3>
        <Button type="primary" size="small" @click="editConfig()">
          <template #icon>
            <AddOutline/>
          </template>
          新建配置
        </Button>
      </div>
      <div class="page-desc">
        支持平台级与项目级两级配置：调用模型时优先使用当前项目的同类型默认配置，取不到再回落到平台级默认配置。
      </div>

      <Spin :spinning="loading" style="width: 100%">
        <div v-if="configs.length" class="config-groups">
          <div v-for="group in groups" :key="group.type" class="config-group">
            <div class="group-header">
              <span class="group-title">{{ group.label }}</span>
              <span class="group-desc">{{ group.desc }}</span>
            </div>
            <div
              v-for="cfg in group.items"
              :key="cfg.id"
              class="config-item"
              :class="{ 'is-default': cfg.isDefault === 1 }"
            >
              <div class="config-info">
                <div class="config-line">
                  <span class="config-name">{{ cfg.configName || '未命名配置' }}</span>
                  <Tag :color="cfg.projectId == null ? 'blue' : 'purple'">
                    {{ cfg.projectId == null ? '平台级' : '项目级' }}
                  </Tag>
                  <Tag v-if="cfg.isDefault === 1" color="success">默认</Tag>
                </div>
                <div class="config-sub">模型：{{ cfg.modelName }} · 端点：{{ cfg.baseUrl }}</div>
                <div class="config-sub">
                  API Key：{{ cfg.apiKey || '未设置' }}
                  <template v-if="cfg.configType === 'CHAT'"> · 思考模式：{{ thinkingModeLabel(cfg.thinkingMode) }}</template>
                  <template v-if="cfg.remark"> · 备注：{{ cfg.remark }}</template>
                </div>
              </div>
              <Space :size="8">
                <Button size="small" @click="editConfig(cfg)">编辑</Button>
                <Button v-if="cfg.isDefault !== 1" size="small" type="primary" ghost @click="setDefaultItem(cfg)">设为默认</Button>
                <Popconfirm :title="deleteConfirmTitle(cfg)" @confirm="deleteItem(cfg.id)">
                  <Button size="small" danger>删除</Button>
                </Popconfirm>
              </Space>
            </div>
          </div>
        </div>
        <Empty v-else description="暂无 AI 模型配置，请新建配置。" style="margin: 20px 0"/>
      </Spin>
    </Card>

    <Drawer v-model:open="editorVisible" :size="520" :title="editing.id ? '编辑 AI 配置' : '新建 AI 配置'">
      <Form :model="form" layout="vertical">
        <FormItem label="适用范围" required>
          <RadioGroup v-model:value="form.scope" :disabled="!!editing.id">
            <RadioButton value="project" :disabled="!projectStore.projectId">
              项目级{{ projectStore.projectName ? `（${projectStore.projectName}）` : '' }}
            </RadioButton>
            <RadioButton value="platform">平台级</RadioButton>
          </RadioGroup>
          <div v-if="editing.id" class="form-hint">适用范围与配置类型创建后不可修改，如需调整请新建配置。</div>
        </FormItem>
        <FormItem label="配置类型" required>
          <RadioGroup v-model:value="form.configType" :disabled="!!editing.id">
            <RadioButton value="CHAT">对话模型</RadioButton>
            <RadioButton value="EMBEDDING">向量模型</RadioButton>
          </RadioGroup>
        </FormItem>
        <FormItem label="配置名称" name="configName" required>
          <Input v-model:value="form.configName" placeholder="如：平台-DeepSeek"/>
        </FormItem>
        <FormItem label="API 地址" name="baseUrl" required>
          <Input v-model:value="form.baseUrl" placeholder="https://api.deepseek.com/v1"/>
        </FormItem>
        <FormItem label="模型名称" name="modelName" required>
          <Input
            v-model:value="form.modelName"
            :placeholder="form.configType === 'CHAT' ? '如：deepseek-chat' : '如：BAAI/bge-m3'"
          />
        </FormItem>
        <FormItem label="API Key" name="apiKey" :required="!editing.id">
          <InputPassword
            v-model:value="form.apiKey"
            :placeholder="editing.id ? '留空表示不修改密钥' : '填写明文 API Key'"
          />
          <div v-if="editing.id" class="form-hint">留空保存时保留原密钥；如需更换请重新输入明文。测试连通性前需填写密钥。</div>
        </FormItem>
        <FormItem v-if="form.configType === 'CHAT'" label="思考模式" name="thinkingMode">
          <Select v-model:value="form.thinkingMode" :options="thinkingModeOptions"/>
        </FormItem>
        <FormItem label="备注" name="remark">
          <TextArea v-model:value="form.remark" :rows="2" placeholder="配置用途说明（可选）"/>
        </FormItem>
      </Form>
      <Alert
        v-if="testResult"
        class="test-result"
        :type="testResult.type"
        :message="testResult.message"
        :show-icon="true"
      />
      <div class="drawer-actions">
        <Button type="primary" :loading="saving" @click="saveItem">保存</Button>
        <Button :loading="testing" @click="testItem">测试连通性</Button>
      </div>
    </Drawer>
  </div>
</template>

<script lang="ts">
export default { name: 'AiConfigIndex' };
</script>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { AddOutline } from '@vicons/ionicons5';
import {
  Alert,
  App,
  Button,
  Card,
  Drawer,
  Empty,
  Form,
  FormItem,
  Input,
  InputPassword,
  Popconfirm,
  RadioButton,
  RadioGroup,
  Select,
  Space,
  Spin,
  Tag,
  TextArea,
} from 'antdv-next';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import { useProjectStore } from '@/store';
import {
  deleteAiConfig,
  listAiConfigs,
  saveAiConfig,
  setDefaultAiConfig,
  testAiConfig,
} from '@/api/MyApi/ai';

const { message } = App.useApp();
const projectStore = useProjectStore();
const configs = ref<any[]>([]);
const loading = ref(false);
const editorVisible = ref(false);
const editing = ref<any>({});
const form = ref<any>({});
const saving = ref(false);
const testing = ref(false);
const testResult = ref<{ type: 'error' | 'success'; message: string } | null>(null);

const CONFIG_TYPE_META = [
  { type: 'CHAT', label: '对话模型', desc: '供 AI 对话等生成场景使用，支持思考模式' },
  { type: 'EMBEDDING', label: '向量模型', desc: '供向量化场景使用' },
];

const thinkingModeOptions = [
  { label: '自动（缺省，不额外注入）', value: 'AUTO' },
  { label: '尝试关闭模型思考', value: 'DISABLED' },
  { label: '开启（当前版本无额外注入）', value: 'ENABLED' },
];

const THINKING_MODE_LABELS: Record<string, string> = {
  AUTO: '自动',
  DISABLED: '尝试关闭',
  ENABLED: '开启',
};

function thinkingModeLabel(mode?: string | null) {
  const key = mode || 'AUTO';
  return THINKING_MODE_LABELS[key] || key;
}

const groups = computed(() =>
  CONFIG_TYPE_META.map((meta) => ({
    ...meta,
    items: configs.value.filter((c) => c.configType === meta.type),
  })).filter((g) => g.items.length > 0),
);

async function loadConfigs() {
  loading.value = true;
  try {
    const res: any = await listAiConfigs();
    configs.value = res.data || [];
  } catch { /* 拦截器已提示错误 */ } finally { loading.value = false; }
}

function editConfig(cfg?: any) {
  testResult.value = null;
  if (cfg) {
    editing.value = cfg;
    form.value = {
      scope: cfg.projectId == null ? 'platform' : 'project',
      configType: cfg.configType || 'CHAT',
      configName: cfg.configName || '',
      baseUrl: cfg.baseUrl || '',
      modelName: cfg.modelName || '',
      apiKey: '',
      thinkingMode: cfg.thinkingMode || 'AUTO',
      remark: cfg.remark || '',
    };
  } else {
    editing.value = {};
    form.value = {
      scope: projectStore.projectId ? 'project' : 'platform',
      configType: 'CHAT',
      configName: '',
      baseUrl: '',
      modelName: '',
      apiKey: '',
      thinkingMode: 'AUTO',
      remark: '',
    };
  }
  editorVisible.value = true;
}

function buildSavePayload() {
  const f = form.value;
  const payload: any = {
    configName: f.configName?.trim() || '',
    configType: f.configType,
    baseUrl: f.baseUrl?.trim() || '',
    modelName: f.modelName?.trim() || '',
    thinkingMode: f.configType === 'CHAT' ? (f.thinkingMode || 'AUTO') : null,
    remark: f.remark?.trim() || '',
    apiKey: f.apiKey?.trim() || '',
  };
  if (editing.value.id) {
    payload.id = editing.value.id;
  } else {
    payload.projectId = f.scope === 'platform' ? null : projectStore.projectId;
  }
  return payload;
}

async function saveItem() {
  const payload = buildSavePayload();
  if (!payload.configName) { message.warning('请填写配置名称'); return; }
  if (!payload.baseUrl) { message.warning('请填写 API 地址'); return; }
  if (!payload.modelName) { message.warning('请填写模型名称'); return; }
  if (!editing.value.id && !payload.apiKey) { message.warning('新建配置必须填写 API Key'); return; }
  if (!editing.value.id && form.value.scope === 'project' && !projectStore.projectId) {
    message.warning('当前未选择项目，无法创建项目级配置');
    return;
  }
  saving.value = true;
  try {
    await saveAiConfig(payload);
    message.success('保存成功');
    editorVisible.value = false;
    loadConfigs();
  } catch { /* 拦截器已提示错误 */ } finally { saving.value = false; }
}

async function testItem() {
  const f = form.value;
  if (!f.configType) { message.warning('请选择配置类型'); return; }
  if (!f.baseUrl?.trim()) { message.warning('请填写 API 地址'); return; }
  if (!f.modelName?.trim()) { message.warning('请填写模型名称'); return; }
  if (!f.apiKey?.trim()) {
    message.warning(editing.value.id ? '请先填写 API Key 再测试连通性' : '请填写 API Key');
    return;
  }
  testing.value = true;
  testResult.value = null;
  try {
    const res: any = await testAiConfig({
      configType: f.configType,
      baseUrl: f.baseUrl.trim(),
      apiKey: f.apiKey.trim(),
      modelName: f.modelName.trim(),
      thinkingMode: f.configType === 'CHAT' ? (f.thinkingMode || 'AUTO') : null,
    });
    const reply = typeof res.data === 'string' && res.data ? res.data : '连接成功';
    testResult.value = { type: 'success', message: `连通性测试成功：${reply}` };
  } catch (err: any) {
    testResult.value = { type: 'error', message: err?.msg || err?.message || '连通性测试失败' };
  } finally { testing.value = false; }
}

async function setDefaultItem(cfg: any) {
  try {
    await setDefaultAiConfig(cfg.id);
    message.success('设置成功');
    loadConfigs();
  } catch { /* 拦截器已提示错误 */ }
}

async function deleteItem(id: number) {
  try {
    await deleteAiConfig(id);
    message.success('删除成功');
    loadConfigs();
  } catch { /* 拦截器已提示错误 */ }
}

function deleteConfirmTitle(cfg: any) {
  return cfg.isDefault === 1
    ? '当前为默认配置，删除后该范围将暂时没有默认配置，确认删除？'
    : '确认删除该配置？';
}

onMounted(() => { loadConfigs(); });
</script>

<style scoped>
.ai-config-page { height: var(--page-container-height, calc(100vh - 60px)); padding: 0 20px 20px; display: flex; flex-direction: column; overflow: hidden; }
.config-card { flex: 1; min-height: 0; overflow-y: auto; margin: 0; }
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 4px; }
.page-desc { font-size: 13px; color: var(--color-text-3); margin-bottom: 16px; }
.config-groups { display: flex; flex-direction: column; gap: 20px; }
.config-group { display: flex; flex-direction: column; gap: 8px; }
.group-header { display: flex; align-items: baseline; gap: 8px; }
.group-title { font-size: 14px; font-weight: 600; }
.group-desc { font-size: 12px; color: var(--color-text-3); }
.config-item { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 16px; border: 1px solid var(--color-border-2); border-radius: 6px; background: var(--color-bg-1); }
.config-item.is-default { border-color: rgb(var(--success-3)); background: rgb(var(--success-1)); }
.config-info { flex: 1; min-width: 0; }
.config-line { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.config-name { font-size: 14px; font-weight: 600; margin-right: 2px; }
.config-sub { font-size: 12px; color: var(--color-text-3); margin-top: 4px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.form-hint { font-size: 12px; color: var(--color-text-3); margin-top: 4px; line-height: 1.5; }
.test-result { margin-top: 4px; }
.drawer-actions { display: flex; gap: 8px; margin-top: 16px; }
</style>
