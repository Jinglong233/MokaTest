<template>
  <div class="knowledge-page" v-if="projectStore.getProjectId">
    <Breadcrumb :items="['menu.ai', 'menu.knowledge']"/>

    <n-card class="general-card">
      <!-- 顶部操作区 -->
      <div class="toolbar" style="margin-top: 15px">
        <n-input
            v-model:value="keyword"
            placeholder="搜索文档标题"
            style="width: 260px"
            clearable
            @keydown.enter="loadData"
            @clear="loadData"
        />
        <n-space :size="8">
          <n-button v-permission="'knowledge:create'" type="primary" @click="openEditor()">
            <template #icon>
              <n-icon :component="AddOutline"/>
            </template>
            新建文档
          </n-button>
          <n-upload
              v-permission="'knowledge:create'"
              :custom-request="handleUpload"
              :show-file-list="false"
              accept=".md,.markdown,.txt"
          >
            <n-button>
              <template #icon>
                <n-icon :component="CloudUploadOutline"/>
              </template>
              上传文档
            </n-button>
          </n-upload>
          <n-popconfirm @positive-click="handleRebuildAll">
            <template #trigger>
              <n-button type="warning" secondary>
                <template #icon>
                  <n-icon :component="RefreshOutline"/>
                </template>
                全量重建
              </n-button>
            </template>
            全量重建所有项目的知识库索引？耗时较长。
          </n-popconfirm>
        </n-space>
      </div>

      <!-- 文档表格 -->
      <n-data-table
          :columns="columns"
          :data="list"
          :loading="loading"
          :pagination="false"
          style="margin-top: 12px"
      />
      <n-empty v-if="!loading && !list.length" description="暂无文档，新建或上传后 AI 生成用例时将自动检索参考"/>
    </n-card>

    <!-- 分块预览抽屉 -->
    <n-drawer v-model:show="chunksVisible" :width="640">
      <n-drawer-content closable :title="`分块预览 - ${chunksDoc?.title || ''}`">
        <n-spin :show="chunksLoading" style="width: 100%">
          <div v-for="chunk in chunks" :key="chunk.id" class="chunk-card">
            <div class="chunk-meta">
              <n-tag size="small">#{{ chunk.chunkIndex + 1 }}</n-tag>
              <span>约 {{ chunk.tokenCount }} tokens</span>
              <n-tag size="small" :type="chunk.hasEmbedding ? 'success' : 'default'">
                {{ chunk.hasEmbedding ? '已向量化' : '关键词检索' }}
              </n-tag>
            </div>
            <pre class="chunk-text">{{ chunk.chunkText }}</pre>
          </div>
          <n-empty v-if="!chunksLoading && !chunks.length" description="暂无分块（索引可能未完成）"/>
        </n-spin>
      </n-drawer-content>
    </n-drawer>
  </div>

  <n-result v-else status="warning" title="请先选择项目"/>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'KnowledgeIndex' };
</script>

<script setup lang="ts">
import {h, onBeforeUnmount, onMounted, ref, resolveDirective, withDirectives} from 'vue';
import type {VNodeChild} from 'vue';
import {NButton, NIcon, NPopconfirm, NSpace, NTag, NTooltip} from 'naive-ui';
import type {DataTableColumns} from 'naive-ui';
import {
  AddOutline,
  CloudUploadOutline,
  CreateOutline,
  ListOutline,
  RefreshOutline,
  TrashOutline,
} from '@vicons/ionicons5';
import {useRouter} from 'vue-router';
import {Message} from '@/ui/compat/message';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import useProjectStore from '@/store/modules/project';
import {
  deleteKnowledgeDoc,
  listKnowledgeChunks,
  listKnowledgeDocs,
  rebuildAllKnowledge,
  rebuildKnowledgeIndex,
  uploadKnowledgeDoc,
} from '@/api/MyApi/knowledge';

const vPermission = resolveDirective('permission');

const projectStore = useProjectStore();
const router = useRouter();

async function handleRebuildAll() {
    try {
        const res: any = await rebuildAllKnowledge();
        Message.success(res.msg || '已触发全量重建');
        loadData();
    } catch (e: any) {
        Message.error(e.response?.data?.msg || '重建失败');
    }
}

const list = ref<any[]>([]);
const loading = ref(false);
const keyword = ref('');
let pollTimer: ReturnType<typeof setInterval> | null = null;

const chunksVisible = ref(false);
const chunksLoading = ref(false);
const chunks = ref<any[]>([]);
const chunksDoc = ref<any>(null);

type TagType = 'default' | 'primary' | 'info' | 'success' | 'warning' | 'error';
const STATUS_TAG_TYPE: Record<string, TagType> = {PENDING: 'default', INDEXING: 'info', READY: 'success', FAILED: 'error'};
function statusTagType(status: string): TagType {
    return STATUS_TAG_TYPE[status] || 'default';
}

function statusText(status: string) {
    return {PENDING: '待索引', INDEXING: '索引中', READY: '已就绪', FAILED: '失败'}[status] || status;
}

function formatTime(t: any) {
    if (!t) return '-';
    const d = new Date(t);
    const pad = (n: number) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

const columns: DataTableColumns<any> = [
  {
    title: '标题', key: 'title', minWidth: 220,
    render(row) {
      return h(NButton, { text: true, type: 'primary', onClick: () => openEditor(row) }, { default: () => row.title });
    },
  },
  {
    title: '类型', key: 'docType', width: 80,
    render(row) { return h(NTag, { size: 'small' }, { default: () => row.docType }); },
  },
  {
    title: '索引状态', key: 'indexStatus', width: 120,
    render(row) {
      return h(NTag, { size: 'small', type: statusTagType(row.indexStatus) }, { default: () => statusText(row.indexStatus) });
    },
  },
  { title: '分块数', key: 'chunkCount', width: 80, align: 'center' },
  {
    title: 'AI 引用', key: 'citeCount', width: 90, align: 'center',
    render(row) {
      return row.citeCount > 0
          ? h(NTag, { size: 'small', type: 'info' }, { default: () => `${row.citeCount} 次` })
          : h('span', { style: 'color: var(--color-text-3)' }, '-');
    },
  },
  {
    title: '更新时间', key: 'updateTime', width: 160,
    render(row) { return formatTime(row.updateTime); },
  },
  {
    title: '操作', key: 'operations', width: 200, align: 'center',
    render(row) {
      const children: VNodeChild[] = [
        h(NTooltip, null, {
          trigger: () => h(NButton, { size: 'tiny', quaternary: true, onClick: () => openChunks(row) },
              { icon: () => h(NIcon, { component: ListOutline }) }),
          default: () => '分块预览',
        }),
      ];
      if (row.indexStatus === 'FAILED') {
        children.push(h(NTooltip, null, {
          trigger: () => withDirectives(
              h(NButton, { size: 'tiny', quaternary: true, type: 'warning', onClick: () => handleRebuild(row) },
                  { icon: () => h(NIcon, { component: RefreshOutline }) }),
              [[vPermission, 'knowledge:update']]
          ),
          default: () => '重建索引',
        }));
      }
      children.push(h(NTooltip, null, {
        trigger: () => withDirectives(
            h(NButton, { size: 'tiny', quaternary: true, onClick: () => openEditor(row) },
                { icon: () => h(NIcon, { component: CreateOutline }) }),
            [[vPermission, 'knowledge:update']]
        ),
        default: () => '编辑',
      }));
      children.push(
          h(NPopconfirm, { onPositiveClick: () => handleDelete(row) }, {
            trigger: () =>
                withDirectives(
                    h(NTooltip, null, {
                      trigger: () =>
                          h(NButton, { size: 'tiny', quaternary: true, type: 'error' },
                              { icon: () => h(NIcon, { component: TrashOutline }) }),
                      default: () => '删除',
                    }),
                    [[vPermission, 'knowledge:delete']]
                ),
            default: () => '删除该文档及其全部分块？（不影响已生成的用例）',
          })
      );
      return h(NSpace, { size: 4, wrap: false }, { default: () => children });
    },
  },
];

async function loadData() {
    loading.value = true;
    try {
        const res: any = await listKnowledgeDocs(keyword.value || undefined);
        list.value = res.data || [];
        // 有索引中的文档时轮询刷新状态
        const indexing = list.value.some((d: any) => d.indexStatus === 'INDEXING' || d.indexStatus === 'PENDING');
        if (indexing && !pollTimer) {
            pollTimer = setInterval(loadData, 5000);
        } else if (!indexing && pollTimer) {
            clearInterval(pollTimer);
            pollTimer = null;
        }
    } finally {
        loading.value = false;
    }
}

function openEditor(record?: any) {
    if (record?.id) {
        router.push({name: 'KnowledgeEdit', query: {id: String(record.id)}});
    } else {
        router.push({name: 'KnowledgeEdit'});
    }
}

async function handleUpload({ file, onSuccess, onError }: any) {
    const raw = file?.file as File | undefined;
    if (!raw) return;
    const formData = new FormData();
    formData.append('file', raw);
    try {
        await uploadKnowledgeDoc(formData);
        Message.success('上传成功，索引构建中');
        onSuccess();
        loadData();
    } catch (e) {
        onError(e);
    }
}

async function handleDelete(record: any) {
    await deleteKnowledgeDoc(record.id);
    Message.success('已删除');
    loadData();
}

async function handleRebuild(record: any) {
    await rebuildKnowledgeIndex(record.id);
    Message.success('已触发重建');
    loadData();
}

async function openChunks(record: any) {
    chunksDoc.value = record;
    chunksVisible.value = true;
    chunksLoading.value = true;
    try {
        const res: any = await listKnowledgeChunks(record.id);
        chunks.value = res.data || [];
    } finally {
        chunksLoading.value = false;
    }
}

onMounted(loadData);
onBeforeUnmount(() => {
    if (pollTimer) clearInterval(pollTimer);
});
</script>

<style scoped>
.knowledge-page {
  padding: 12px 16px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
  box-sizing: border-box;
  overflow-y: auto;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.chunk-card {
  border: 1px solid var(--color-border-2);
  border-radius: 6px;
  padding: 8px 10px;
  margin-bottom: 10px;
}

.chunk-meta {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 12px;
  color: var(--color-text-3);
  margin-bottom: 6px;
}

.chunk-text {
  margin: 0;
  font-size: 12px;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 200px;
  overflow-y: auto;
  color: var(--color-text-2);
}
</style>
