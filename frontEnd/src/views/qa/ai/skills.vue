<template>
  <div class="ai-skills-page">
    <Breadcrumb :items="['menu.ai', 'menu.qa.aiSkillsMgmt']" />

    <Card :bordered="false">
      <div class="toolbar">
        <h3 style="margin: 0">{{ $t('qa.ai.skills.title') }}</h3>
        <Button type="primary" @click="openEditor()">
          <template #icon><icon-plus /></template>
          {{ $t('qa.ai.skills.add') }}
        </Button>
      </div>

      <Spin :spinning="defLoading" style="width: 100%">
        <div v-if="definitions.length" class="skill-grid">
          <div v-for="item in definitions" :key="item.id" class="skill-card" :class="{ disabled: item.enabled !== 1 }">
            <div class="skill-card-header">
              <div class="skill-name" @click="openEditor(item)">
                {{ item.name }}
              </div>
              <Switch :checked="item.enabled === 1" size="small" @change="handleToggle(item.id)" />
            </div>
            <div class="skill-desc">{{ item.description || $t('qa.ai.skills.noDesc') }}</div>
            <div class="skill-card-footer">
              <span class="skill-time">{{ item.updateTime?.slice(0, 10) }}</span>
              <Space size="small">
                <Button size="small" @click="openEditor(item)">{{ $t('qa.ai.common.edit') }}</Button>
                <Popconfirm :title="$t('qa.ai.skills.deleteConfirm')" @confirm="handleDelete(item.id)">
                  <Button size="small" danger>{{ $t('qa.common.delete') }}</Button>
                </Popconfirm>
              </Space>
            </div>
          </div>
        </div>
        <Empty v-else :description="$t('qa.ai.skills.empty')" style="padding: 60px 0" />
      </Spin>
    </Card>

    <!-- 编辑弹窗 -->
    <Modal v-model:open="editorVisible" :title="editing?.id ? $t('qa.ai.skills.edit') : $t('qa.ai.skills.add')" :width="600" @ok="handleSave">
      <Form :model="editing" layout="vertical">
        <FormItem name="name" :label="$t('qa.ai.skills.name')" required>
          <Input v-model:value="editing.name" :placeholder="$t('qa.ai.skills.namePlaceholder')" />
        </FormItem>
        <FormItem name="description" :label="$t('qa.ai.skills.desc')">
          <TextArea v-model:value="editing.description" :placeholder="$t('qa.ai.skills.descPlaceholder')" :auto-size="{ minRows: 1, maxRows: 3 }" />
        </FormItem>
        <FormItem name="systemPrompt" :label="$t('qa.ai.skills.content')" required>
          <TextArea v-model:value="editing.systemPrompt" :placeholder="$t('qa.ai.skills.contentPlaceholder')" :auto-size="{ minRows: 6, maxRows: 15 }" />
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { useI18n } from 'vue-i18n';
import { App, Button, Card, Empty, Form, FormItem, Input, Modal, Popconfirm, Space, Spin, Switch, TextArea } from 'antdv-next';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import {
  listSkillDefinitions, createSkillDefinition, updateSkillDefinition, deleteSkillDefinition, toggleSkillDefinition,
} from '@/api/MyApi/ai';

const { t } = useI18n();
const { message } = App.useApp();

const definitions = ref<any[]>([]);
const defLoading = ref(false);
const editorVisible = ref(false);
const editing = ref<any>({});

async function loadDefinitions() {
  defLoading.value = true;
  try {
    const res: any = await listSkillDefinitions();
    if (res.code === 200) definitions.value = res.data || [];
  } catch { /* */ } finally { defLoading.value = false; }
}

function openEditor(record?: any) {
  if (record) {
    editing.value = { ...record };
  } else {
    editing.value = {};
  }
  editorVisible.value = true;
}

async function handleSave() {
  const e = editing.value;
  if (!e.name || !e.systemPrompt) {
    message.warning(t('qa.ai.skills.fillRequired'));
    return;
  }
  const payload = {
    name: e.name,
    description: e.description || '',
    systemPrompt: e.systemPrompt,
  };
  try {
    if (e.id) {
      await updateSkillDefinition(e.id, payload);
    } else {
      await createSkillDefinition(payload);
    }
    message.success(t('qa.ai.skills.saveSuccess'));
    editorVisible.value = false;
    loadDefinitions();
  } catch (err: any) {
    message.error(err.response?.data?.msg || t('qa.ai.skills.saveFailed'));
  }
}

async function handleToggle(id: number) {
  await toggleSkillDefinition(id);
  message.success(t('qa.ai.skills.toggleSuccess'));
  loadDefinitions();
}

async function handleDelete(id: number) {
  await deleteSkillDefinition(id);
  message.success(t('qa.ai.common.deleted'));
  loadDefinitions();
}

onMounted(() => {
  loadDefinitions();
});
</script>

<style scoped>
.ai-skills-page {
  padding: 12px 20px 16px;
  display: flex;
  flex-direction: column;
  min-height: calc(100vh - 120px);
}
.ai-skills-page :deep(.ant-card) {
  flex: 1;
  display: flex;
  flex-direction: column;
}
.ai-skills-page :deep(.ant-card-body) {
  flex: 1;
  display: flex;
  flex-direction: column;
}
.toolbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }

.skill-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 16px;
  flex: 1;
}

.skill-card {
  background: var(--color-bg-1);
  border: 1px solid var(--color-border-2);
  border-radius: 8px;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.skill-card:hover {
  border-color: rgb(var(--primary-6));
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.08);
}
.skill-card.disabled {
  opacity: 0.6;
}

.skill-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.skill-name {
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  color: var(--color-text-1);
}
.skill-name:hover {
  color: rgb(var(--primary-6));
}

.skill-desc {
  color: var(--color-text-3);
  font-size: 13px;
  line-height: 1.5;
  min-height: 20px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.skill-sources {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.skill-card-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: auto;
  padding-top: 8px;
  border-top: 1px solid var(--color-fill-2);
}
.skill-time {
  color: var(--color-text-4);
  font-size: 12px;
}
</style>
