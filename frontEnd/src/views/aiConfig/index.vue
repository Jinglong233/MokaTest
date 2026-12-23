<template>
  <div class="ai-config-page">
    <Breadcrumb :items="['menu.ai', 'menu.aiConfig']"/>
    <Card variant="borderless" class="config-card">
      <div class="page-toolbar">
        <span class="page-desc">当前项目：{{ projectStore.projectName || '未选择' }}，同类型任务优先使用默认配置。</span>
        <Button type="primary" @click="editConfig()">
          <template #icon>
            <AddOutline/>
          </template>
          新建配置
        </Button>
      </div>

      <Spin :spinning="loading" style="width: 100%">
        <div v-if="sortedConfigs.length" class="config-list">
          <div
            v-for="cfg in sortedConfigs"
            :key="cfg.id"
            class="config-item"
            :class="{ 'is-default': cfg.isDefault === 1 }"
          >
            <div class="config-info">
              <div class="config-line">
                <span class="config-name">{{ cfg.configName || '未命名配置' }}</span>
                <Tag class="type-tag">{{ CONFIG_TYPE_MAP[cfg.configType] || cfg.configType }}</Tag>
                <span v-if="cfg.isDefault === 1" class="default-label">
                  <span class="default-dot"/>默认
                </span>
                <span v-if="cfg.remark" class="config-remark" :title="cfg.remark">{{ cfg.remark }}</span>
              </div>
              <div class="config-sub">
                <span class="model-name">{{ cfg.modelName }}</span>
                <span class="endpoint-text" :title="cfg.baseUrl">{{ cfg.baseUrl }}</span>
              </div>
            </div>
            <Space :size="4" class="config-actions">
              <Button size="small" type="link" @click="editConfig(cfg)">编辑</Button>
              <Button v-if="cfg.isDefault !== 1" size="small" type="link" @click="setDefaultItem(cfg)">设为默认</Button>
              <Popconfirm :title="deleteConfirmTitle(cfg)" @confirm="deleteItem(cfg.id)">
                <Button size="small" type="link" danger>删除</Button>
              </Popconfirm>
            </Space>
          </div>
        </div>
        <Empty v-else description="暂无 AI 模型配置，请新建配置。" style="margin: 20px 0"/>
      </Spin>
    </Card>

    <Drawer
      v-model:open="editorVisible"
      :size="520"
      :title="editing.id ? '编辑 AI 配置' : '新建 AI 配置'"
      @close="revealedKey = ''"
    >
      <Form :model="form" layout="vertical">
        <FormItem label="配置类型" required>
          <RadioGroup v-model:value="form.configType" :disabled="!!editing.id">
            <RadioButton value="CHAT">对话模型</RadioButton>
            <RadioButton value="EMBEDDING">向量模型</RadioButton>
          </RadioGroup>
        </FormItem>
        <FormItem label="配置名称" name="configName" required>
          <Input v-model:value="form.configName" placeholder="如：DeepSeek 生产环境"/>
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
            :placeholder="editing.id
              ? (editing.apiKey ? `当前密钥：${editing.apiKey}（留空不修改）` : '留空表示不修改密钥')
              : '填写明文 API Key'"
          />
          <div v-if="editing.id" class="form-hint">
            当前已保存密钥：{{ editing.apiKey || '已设置' }}。留空保存或测试连通性均使用原密钥，输入新内容则替换密钥。
            <Button type="link" size="small" class="view-key-btn" :loading="revealingKey" @click="toggleRevealKey">
              {{ revealedKey ? '隐藏' : '查看完整密钥' }}
            </Button>
          </div>
          <div v-if="revealedKey" class="revealed-key-box">
            <span class="revealed-key-text">{{ revealedKey }}</span>
            <Button size="small" class="copy-key-btn" @click="copyRevealedKey">复制</Button>
          </div>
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
        <Button type="primary" :loading="saving" :disabled="testing" @click="saveItem">保存并验证</Button>
        <Button :loading="testing" :disabled="saving" @click="testItem">测试连通性</Button>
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
  getAiConfigKey,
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
const revealedKey = ref('');
const revealingKey = ref(false);

const CONFIG_TYPE_MAP: Record<string, string> = {
  CHAT: '对话模型',
  EMBEDDING: '向量模型',
};

const thinkingModeOptions = [
  { label: '自动（缺省，不额外注入）', value: 'AUTO' },
  { label: '尝试关闭模型思考', value: 'DISABLED' },
  { label: '开启（当前版本无额外注入）', value: 'ENABLED' },
];

const sortedConfigs = computed(() =>
  [...configs.value].sort((a, b) => (b.isDefault === 1 ? 1 : 0) - (a.isDefault === 1 ? 1 : 0)),
);

async function loadConfigs() {
  loading.value = true;
  try {
    const res: any = await listAiConfigs();
    const currentProjectId = Number(projectStore.projectId);
    configs.value = (res.data || []).filter(
      (item: any) => item.projectId != null && Number(item.projectId) === currentProjectId,
    );
  } catch { /* 拦截器已提示错误 */ } finally { loading.value = false; }
}

function editConfig(cfg?: any) {
  testResult.value = null;
  revealedKey.value = '';
  if (cfg) {
    editing.value = cfg;
    form.value = {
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
    projectId: projectStore.projectId,
  };
  if (editing.value.id) {
    payload.id = editing.value.id;
  }
  return payload;
}

async function saveItem() {
  const payload = buildSavePayload();
  if (!projectStore.projectId) { message.warning('请先选择项目'); return; }
  if (!payload.configName) { message.warning('请填写配置名称'); return; }
  if (!payload.baseUrl) { message.warning('请填写 API 地址'); return; }
  if (!payload.modelName) { message.warning('请填写模型名称'); return; }
  if (!editing.value.id && !payload.apiKey) { message.warning('新建配置必须填写 API Key'); return; }
  saving.value = true;
  try {
    await saveAiConfig(payload);
    message.success('验证通过，已保存');
    editorVisible.value = false;
    loadConfigs();
  } catch (err: any) {
    testResult.value = {
      type: 'error',
      message: err?.msg || err?.response?.data?.msg || err?.message || '保存失败',
    };
  } finally { saving.value = false; }
}

async function toggleRevealKey() {
  if (revealedKey.value) {
    revealedKey.value = '';
    return;
  }
  if (!editing.value.id) return;
  revealingKey.value = true;
  try {
    const res: any = await getAiConfigKey(editing.value.id);
    revealedKey.value = typeof res.data === 'string' ? res.data : '';
  } catch {
    // 拦截器已提示错误
  } finally {
    revealingKey.value = false;
  }
}

async function copyRevealedKey() {
  try {
    await navigator.clipboard.writeText(revealedKey.value);
    message.success('已复制密钥');
  } catch {
    message.warning('复制失败，请手动选中复制');
  }
}

async function testItem() {
  const f = form.value;
  if (!f.configType) { message.warning('请选择配置类型'); return; }
  if (!f.baseUrl?.trim()) { message.warning('请填写 API 地址'); return; }
  if (!f.modelName?.trim()) { message.warning('请填写模型名称'); return; }
  if (!f.apiKey?.trim() && !editing.value.id) {
    message.warning('请填写 API Key');
    return;
  }
  testing.value = true;
  testResult.value = null;
  try {
    const res: any = await testAiConfig({
      id: editing.value.id || undefined,
      projectId: projectStore.projectId,
      configType: f.configType,
      baseUrl: f.baseUrl.trim(),
      apiKey: f.apiKey?.trim() || undefined,
      modelName: f.modelName.trim(),
      thinkingMode: f.configType === 'CHAT' ? (f.thinkingMode || 'AUTO') : null,
    });
    const reply = typeof res.data === 'string' && res.data ? res.data : '连接成功';
    testResult.value = { type: 'success', message: `连通性测试成功：${reply}` };
  } catch (err: any) {
    testResult.value = {
      type: 'error',
      message: err?.msg || err?.response?.data?.msg || err?.message || '连通性测试失败',
    };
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
    ? '当前为默认配置，删除后该类型将暂时没有默认配置，确认删除？'
    : '确认删除该配置？';
}

onMounted(() => { loadConfigs(); });
</script>

<style scoped>
.ai-config-page { height: var(--page-container-height, calc(100vh - 60px)); padding: 0 20px 20px; display: flex; flex-direction: column; overflow: hidden; }
.config-card { flex: 1; min-height: 0; overflow-y: auto; margin: 0; box-shadow: none; }
.page-toolbar { display: flex; justify-content: space-between; align-items: center; gap: 16px; margin-bottom: 16px; }
.page-desc { font-size: 13px; color: var(--color-text-3); }
.config-list { display: flex; flex-direction: column; gap: 10px; }
.config-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  border: 1px solid var(--color-border-1);
  border-radius: 8px;
  background: var(--color-bg-1);
  transition: border-color 0.2s;
}
.config-item:hover {
  border-color: var(--color-border-2);
}
.config-item.is-default,
.config-item.is-default:hover {
  border-color: var(--ant-color-primary-border, var(--ant-color-primary));
  background: var(--ant-color-primary-bg);
}
.config-actions {
  flex-shrink: 0;
}
.config-info { flex: 1; min-width: 0; }
.config-line { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.config-name { font-size: 16px; font-weight: 600; margin-right: 4px; color: var(--color-text-1); }
.config-line :deep(.ant-tag) { font-size: 13px; margin-inline-end: 0; }
.type-tag {
  color: var(--ant-color-primary);
  background: var(--ant-color-primary-bg);
  border-color: var(--ant-color-primary-border, transparent);
}
.default-label {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 13px;
  color: var(--ant-color-primary);
}
.default-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ant-color-primary);
}
.config-remark {
  max-width: 280px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  color: var(--color-text-3);
}
.config-sub { display: flex; align-items: center; gap: 8px; margin-top: 8px; min-width: 0; font-size: 13px; }
.model-name {
  flex-shrink: 0;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--color-fill-1);
  color: var(--color-text-2);
  font-family: monospace;
}
.endpoint-text { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--color-text-3); }
.form-hint { font-size: 12px; color: var(--color-text-3); margin-top: 4px; line-height: 1.5; }
.view-key-btn { height: auto; padding: 0; margin-left: 8px; font-size: 12px; }
.revealed-key-box {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 8px;
  padding: 6px 10px;
  border-radius: 4px;
  background: var(--color-fill-1);
}
.revealed-key-text { min-width: 0; font-family: monospace; font-size: 12px; word-break: break-all; color: var(--color-text-1); }
.copy-key-btn { flex-shrink: 0; }
.test-result { margin-top: 4px; }
.drawer-actions { display: flex; gap: 8px; margin-top: 16px; }
</style>
