<template>
  <div class="ai-config-page">
    <Breadcrumb :items="['menu.ai', 'menu.aiConfig']"/>
    <n-card :bordered="false" class="config-card">
      <div class="page-header">
        <h3 style="margin: 0">AI 配置</h3>
        <n-button type="primary" size="small" @click="editConfig()">
          <template #icon>
            <n-icon :component="AddOutline"/>
          </template>
          新建配置
        </n-button>
      </div>
      <div class="page-desc">
        为本项目独立配置 AI 模型接入（endpoint/key/模型/thinking）。未配置时该项目的 AI 功能不可用。
      </div>

      <n-spin :show="loading" style="width: 100%">
        <div v-if="configs.length" class="config-list">
          <div v-for="cfg in configs" :key="cfg.id" class="config-item" :class="{ active: cfg.enabled === 1 }">
            <div class="config-info">
              <span class="config-name">{{ cfg.configName || cfg.chatModel }}</span>
              <n-tag v-if="cfg.enabled === 1" type="success" size="small">生效中</n-tag>
              <span class="config-sub">{{ cfg.chatModel }} · {{ cfg.baseUrl }}</span>
              <span v-if="cfg.embeddingModel" class="config-sub">向量模型：{{ cfg.embeddingModel }}</span>
              <span v-if="cfg.remark" class="config-sub">{{ cfg.remark }}</span>
            </div>
            <n-space :size="8">
              <n-button size="tiny" @click="editConfig(cfg)">编辑</n-button>
              <n-button v-if="cfg.enabled !== 1" size="tiny" type="primary" secondary @click="activateItem(cfg.id)">激活</n-button>
              <n-button v-else size="tiny" type="warning" secondary @click="deactivateItem(cfg.id)">停用</n-button>
              <n-popconfirm @positive-click="deleteItem(cfg.id)">
                <template #trigger>
                  <n-button size="tiny" type="error" secondary :disabled="cfg.enabled === 1">删除</n-button>
                </template>
                确认删除？
              </n-popconfirm>
            </n-space>
          </div>
        </div>
        <n-empty v-else description="本项目暂无 AI 配置，AI 功能不可用。请新建配置。" style="margin: 20px 0"/>
      </n-spin>
    </n-card>

    <!-- 编辑抽屉 -->
    <n-drawer v-model:show="editorVisible" :width="520">
      <n-drawer-content closable :title="editing?.id ? '编辑 AI 配置' : '新建 AI 配置'">
        <n-form :model="editing" label-placement="top">
          <n-form-item label="配置名称" path="configName">
            <n-input v-model:value="editing.configName" placeholder="如：项目专用-DeepSeek"/>
          </n-form-item>
          <n-form-item label="API 地址" path="baseUrl">
            <n-input v-model:value="editing.baseUrl" placeholder="https://api.openai.com/v1"/>
          </n-form-item>
          <n-form-item label="API Key" path="apiKey">
            <n-input
                v-model:value="editing.apiKey"
                type="password"
                show-password-on="click"
                :placeholder="editing?.id ? '留空不修改' : '填写 API Key'"
            />
          </n-form-item>
          <n-form-item label="对话模型" path="chatModel">
            <n-input v-model:value="editing.chatModel" placeholder="如：deepseek-chat"/>
          </n-form-item>
          <n-form-item label="向量模型" path="embeddingModel">
            <n-input v-model:value="editing.embeddingModel" placeholder="如：text-embedding-3-small"/>
          </n-form-item>
          <n-form-item label="Thinking 模式" path="thinkingMode">
            <n-select v-model:value="editing.thinkingMode" :options="thinkingModeOptions"/>
          </n-form-item>
          <n-form-item label="备注" path="remark">
            <n-input v-model:value="editing.remark" placeholder="配置用途说明（可选）"/>
          </n-form-item>
          <n-form-item :show-label="false">
            <n-checkbox v-model:checked="enabledChecked">保存后立即激活</n-checkbox>
          </n-form-item>
        </n-form>
        <div style="display: flex; gap: 8px; margin-top: 16px">
          <n-button type="primary" :loading="saving" @click="saveItem">保存</n-button>
          <n-button :loading="testing" @click="testItem">连通性测试</n-button>
        </div>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>

<script lang="ts">
export default { name: 'AiConfigIndex' };
</script>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { AddOutline } from '@vicons/ionicons5';
import { Message } from '@/ui/compat/message';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import { useProjectStore } from '@/store';
import { listAiConfigs, saveAiConfig, activateAiConfig, deactivateAiConfig, deleteAiConfig, testAiConfig } from '@/api/MyApi/ai';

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
  if (!e.configName || !e.baseUrl || !e.chatModel || !e.embeddingModel) { Message.warning('请填写名称、API 地址、对话模型和向量模型'); return; }
  if (!e.id && !e.apiKey) { Message.warning('新建配置请填写 API Key'); return; }
  saving.value = true;
  try {
    await saveAiConfig(e);
    Message.success('保存成功');
    editorVisible.value = false;
    loadConfigs();
  } catch (err: any) { Message.error(err.response?.data?.msg || '保存失败'); }
  finally { saving.value = false; }
}

async function testItem() {
  const e = { ...editing.value, enabled: editing.value.enabled ? 1 : 0 };
  if (!e.baseUrl || !e.chatModel) { Message.warning('请填写 API 地址和对话模型'); return; }
  testing.value = true;
  try {
    const res: any = await testAiConfig(e);
    Message.success(res.data?.msg || '连接成功');
  } catch (err: any) { Message.error(err.response?.data?.msg || '连接失败'); }
  finally { testing.value = false; }
}

async function activateItem(id: number) {
  try { await activateAiConfig(id); Message.success('已激活'); loadConfigs(); }
  catch (err: any) { Message.error(err.response?.data?.msg || '激活失败'); }
}

async function deactivateItem(id: number) {
  try { await deactivateAiConfig(id); Message.success('已停用'); loadConfigs(); }
  catch (err: any) { Message.error(err.response?.data?.msg || '停用失败'); }
}

async function deleteItem(id: number) {
  try { await deleteAiConfig(id); Message.success('已删除'); loadConfigs(); }
  catch (err: any) { Message.error(err.response?.data?.msg || '删除失败'); }
}

onMounted(() => { loadConfigs(); });
</script>

<style scoped>
.ai-config-page { height: var(--page-container-height, calc(100vh - 60px)); display: flex; flex-direction: column; overflow: hidden; }
.config-card { flex: 1; min-height: 0; overflow-y: auto; margin: 15px; }
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 4px; }
.page-desc { font-size: 13px; color: var(--color-text-3); margin-bottom: 16px; }
.config-list { display: flex; flex-direction: column; gap: 8px; }
.config-item { display: flex; align-items: center; justify-content: space-between; padding: 12px 16px; border: 1px solid var(--color-border-2); border-radius: 6px; background: var(--color-bg-1); }
.config-item.active { border-color: rgb(var(--success-3)); background: rgb(var(--success-1)); }
.config-info { flex: 1; min-width: 0; }
.config-name { font-size: 14px; font-weight: 600; margin-right: 8px; }
.config-sub { font-size: 12px; color: var(--color-text-3); display: block; margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
