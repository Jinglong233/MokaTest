<template>
  <div class="ai-config-page">
    <Breadcrumb :items="['menu.ai', 'menu.aiConfig']"/>
    <Card variant="borderless" class="config-card">
      <div class="page-header">
        <h3 style="margin: 0">AI 配置</h3>
        <Button type="primary" size="small" @click="editConfig()">
          <template #icon>
            <AddOutline/>
          </template>
          新建配置
        </Button>
      </div>
      <div class="page-desc">
        为本项目独立配置 AI 模型接入（endpoint/key/模型/thinking）。未配置时该项目的 AI 功能不可用。
      </div>

      <Spin :spinning="loading" style="width: 100%">
        <div v-if="configs.length" class="config-list">
          <div v-for="cfg in configs" :key="cfg.id" class="config-item" :class="{ active: cfg.enabled === 1 }">
            <div class="config-info">
              <span class="config-name">{{ cfg.configName || cfg.chatModel }}</span>
              <Tag v-if="cfg.enabled === 1" color="success">生效中</Tag>
              <span class="config-sub">{{ cfg.chatModel }} · {{ cfg.baseUrl }}</span>
              <span v-if="cfg.embeddingModel" class="config-sub">向量模型：{{ cfg.embeddingModel }}</span>
              <span v-if="cfg.remark" class="config-sub">{{ cfg.remark }}</span>
            </div>
            <Space :size="8">
              <Button size="small" @click="editConfig(cfg)">编辑</Button>
              <Button v-if="cfg.enabled !== 1" size="small" type="primary" ghost @click="activateItem(cfg.id)">激活</Button>
              <Button v-else size="small" danger ghost @click="deactivateItem(cfg.id)">停用</Button>
              <Popconfirm title="确认删除？" @confirm="deleteItem(cfg.id)">
                <Button size="small" danger :disabled="cfg.enabled === 1">删除</Button>
              </Popconfirm>
            </Space>
          </div>
        </div>
        <Empty v-else description="本项目暂无 AI 配置，AI 功能不可用。请新建配置。" style="margin: 20px 0"/>
      </Spin>
    </Card>

    <!-- 编辑抽屉 -->
    <Drawer v-model:open="editorVisible" :size="520" :title="editing?.id ? '编辑 AI 配置' : '新建 AI 配置'">
      <Form :model="editing" layout="vertical">
        <FormItem label="配置名称" name="configName">
          <Input v-model:value="editing.configName" placeholder="如：项目专用-DeepSeek"/>
        </FormItem>
        <FormItem label="API 地址" name="baseUrl">
          <Input v-model:value="editing.baseUrl" placeholder="https://api.openai.com/v1"/>
        </FormItem>
        <FormItem label="API Key" name="apiKey">
          <InputPassword
              v-model:value="editing.apiKey"
              :placeholder="editing?.id ? '留空不修改' : '填写 API Key'"
          />
        </FormItem>
        <FormItem label="对话模型" name="chatModel">
          <Input v-model:value="editing.chatModel" placeholder="如：deepseek-chat"/>
        </FormItem>
        <FormItem label="向量模型" name="embeddingModel">
          <Input v-model:value="editing.embeddingModel" placeholder="如：text-embedding-3-small"/>
        </FormItem>
        <FormItem label="Thinking 模式" name="thinkingMode">
          <Select v-model:value="editing.thinkingMode" :options="thinkingModeOptions"/>
        </FormItem>
        <FormItem label="备注" name="remark">
          <Input v-model:value="editing.remark" placeholder="配置用途说明（可选）"/>
        </FormItem>
        <FormItem>
          <Checkbox v-model:checked="enabledChecked">保存后立即激活</Checkbox>
        </FormItem>
      </Form>
      <div style="display: flex; gap: 8px; margin-top: 16px">
        <Button type="primary" :loading="saving" @click="saveItem">保存</Button>
        <Button :loading="testing" @click="testItem">连通性测试</Button>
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
  App,
  Button,
  Card,
  Checkbox,
  Drawer,
  Empty,
  Form,
  FormItem,
  Input,
  InputPassword,
  Popconfirm,
  Select,
  Space,
  Spin,
  Tag,
} from 'antdv-next';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import { useProjectStore } from '@/store';
import { listAiConfigs, saveAiConfig, activateAiConfig, deactivateAiConfig, deleteAiConfig, testAiConfig } from '@/api/MyApi/ai';

const { message } = App.useApp();
const projectStore = useProjectStore();
const configs = ref<any[]>([]);
const loading = ref(false);
const editorVisible = ref(false);
const editing = ref<any>({});
const saving = ref(false);
const testing = ref(false);

const thinkingModeOptions = [
  { label: '自动（按厂商适配）', value: 'AUTO' },
  { label: '强制关闭', value: 'DISABLED' },
  { label: '强制开启', value: 'ENABLED' },
];

const enabledChecked = computed({
  get: () => editing.value.enabled === 1,
  set: (v: boolean) => { editing.value.enabled = v ? 1 : 0; },
});

async function loadConfigs() {
  loading.value = true;
  try {
    const res: any = await listAiConfigs();
    if (res.code === 200) configs.value = res.data || [];
  } catch { /* ignore */ } finally { loading.value = false; }
}

function editConfig(cfg?: any) {
  if (cfg) {
    editing.value = { ...cfg, apiKey: '' };
  } else {
    editing.value = { thinkingMode: 'AUTO', enabled: 0, projectId: projectStore.projectId };
  }
  editorVisible.value = true;
}

async function saveItem() {
  const e = { ...editing.value, enabled: editing.value.enabled ? 1 : 0 };
  if (!e.configName || !e.baseUrl || !e.chatModel || !e.embeddingModel) { message.warning('请填写名称、API 地址、对话模型和向量模型'); return; }
  if (!e.id && !e.apiKey) { message.warning('新建配置请填写 API Key'); return; }
  saving.value = true;
  try {
    await saveAiConfig(e);
    message.success('保存成功');
    editorVisible.value = false;
    loadConfigs();
  } catch (err: any) { message.error(err.response?.data?.msg || '保存失败'); }
  finally { saving.value = false; }
}

async function testItem() {
  const e = { ...editing.value, enabled: editing.value.enabled ? 1 : 0 };
  if (!e.baseUrl || !e.chatModel) { message.warning('请填写 API 地址和对话模型'); return; }
  testing.value = true;
  try {
    const res: any = await testAiConfig(e);
    message.success(res.data?.msg || '连接成功');
  } catch (err: any) { message.error(err.response?.data?.msg || '连接失败'); }
  finally { testing.value = false; }
}

async function activateItem(id: number) {
  try { await activateAiConfig(id); message.success('已激活'); loadConfigs(); }
  catch (err: any) { message.error(err.response?.data?.msg || '激活失败'); }
}

async function deactivateItem(id: number) {
  try { await deactivateAiConfig(id); message.success('已停用'); loadConfigs(); }
  catch (err: any) { message.error(err.response?.data?.msg || '停用失败'); }
}

async function deleteItem(id: number) {
  try { await deleteAiConfig(id); message.success('已删除'); loadConfigs(); }
  catch (err: any) { message.error(err.response?.data?.msg || '删除失败'); }
}

onMounted(() => { loadConfigs(); });
</script>

<style scoped>
.ai-config-page { height: var(--page-container-height, calc(100vh - 60px)); padding: 0 20px 20px; display: flex; flex-direction: column; overflow: hidden; }
.config-card { flex: 1; min-height: 0; overflow-y: auto; margin: 0; }
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 4px; }
.page-desc { font-size: 13px; color: var(--color-text-3); margin-bottom: 16px; }
.config-list { display: flex; flex-direction: column; gap: 8px; }
.config-item { display: flex; align-items: center; justify-content: space-between; padding: 12px 16px; border: 1px solid var(--color-border-2); border-radius: 6px; background: var(--color-bg-1); }
.config-item.active { border-color: rgb(var(--success-3)); background: rgb(var(--success-1)); }
.config-info { flex: 1; min-width: 0; }
.config-name { font-size: 14px; font-weight: 600; margin-right: 8px; }
.config-sub { font-size: 12px; color: var(--color-text-3); display: block; margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
