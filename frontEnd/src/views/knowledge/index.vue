<template>
  <div class="knowledge-page" v-if="projectStore.getProjectId">
    <Breadcrumb :items="['menu.ai', 'menu.knowledge']"/>

    <Card class="knowledge-card general-card">
      <!-- 顶部操作区 -->
      <div class="toolbar">
        <div class="filter-field">
          <label class="filter-label">标题</label>
          <Input
              v-model:value="keyword"
              placeholder="搜索文档标题"
              allow-clear
              @keydown.enter="loadData"
              @clear="loadData"
          />
        </div>
        <Space :size="8">
          <Button v-permission="'knowledge:create'" type="primary" @click="openEditor()">
            <template #icon>
              <AddOutline/>
            </template>
            新建文档
          </Button>
          <Upload
              v-permission="'knowledge:create'"
              :custom-request="handleUpload"
              :show-upload-list="false"
              accept=".md,.markdown,.txt"
          >
            <Button>
              <template #icon>
                <CloudUploadOutline/>
              </template>
              上传文档
            </Button>
          </Upload>
          <Popconfirm title="全量重建所有项目的知识库索引？耗时较长。" @confirm="handleRebuildAll">
            <Button style="color: #ff7d00; border-color: #ffd591; background: #fff7e8">
              <template #icon>
                <RefreshOutline/>
              </template>
              全量重建
            </Button>
          </Popconfirm>
        </Space>
      </div>

      <!-- 文档表格 -->
      <div class="table-wrap">
      <Table
          :columns="columns"
          :data-source="list"
          :loading="loading"
          :pagination="false"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'title'">
            <Button type="link" style="padding: 0" @click="openEditor(record)">{{ record.title }}</Button>
          </template>
          <template v-else-if="column.key === 'docType'">
            <Tag>{{ record.docType }}</Tag>
          </template>
          <template v-else-if="column.key === 'indexStatus'">
            <Tag :color="statusTagColor(record.indexStatus)">{{ statusText(record.indexStatus) }}</Tag>
          </template>
          <template v-else-if="column.key === 'citeCount'">
            <Tag v-if="record.citeCount > 0" color="blue">{{ record.citeCount }} 次</Tag>
            <span v-else style="color: #86909c">-</span>
          </template>
          <template v-else-if="column.key === 'updateTime'">
            {{ formatTime(record.updateTime) }}
          </template>
          <template v-else-if="column.key === 'operations'">
            <Space :size="4">
              <Tooltip title="分块预览">
                <Button type="text" size="small" @click="openChunks(record)">
                  <template #icon>
                    <ListOutline/>
                  </template>
                </Button>
              </Tooltip>
              <Tooltip v-if="record.indexStatus === 'FAILED'" title="重建索引">
                <Button v-permission="'knowledge:update'" type="text" size="small" @click="handleRebuild(record)">
                  <template #icon>
                    <RefreshOutline style="color: #f0a020"/>
                  </template>
                </Button>
              </Tooltip>
              <Tooltip title="编辑">
                <Button v-permission="'knowledge:update'" type="text" size="small" @click="openEditor(record)">
                  <template #icon>
                    <CreateOutline/>
                  </template>
                </Button>
              </Tooltip>
              <Tooltip title="删除">
                <Popconfirm title="删除该文档及其全部分块？（不影响已生成的用例）" @confirm="handleDelete(record)">
                  <Button v-permission="'knowledge:delete'" type="text" size="small" danger>
                    <template #icon>
                      <TrashOutline/>
                    </template>
                  </Button>
                </Popconfirm>
              </Tooltip>
            </Space>
          </template>
        </template>
      </Table>
      </div>
      <Empty v-if="!loading && !list.length" description="暂无文档，新建或上传后 AI 生成用例时将自动检索参考"/>
    </Card>

    <!-- 分块预览抽屉 -->
    <Drawer v-model:open="chunksVisible" :size="640" :title="`分块预览 - ${chunksDoc?.title || ''}`">
      <Spin :spinning="chunksLoading" style="width: 100%">
        <div v-for="chunk in chunks" :key="chunk.id" class="chunk-card">
          <div class="chunk-meta">
            <Tag>#{{ chunk.chunkIndex + 1 }}</Tag>
            <span>{{ chunk.tokenCount }} 字符</span>
            <Tag :color="chunk.hasEmbedding ? 'green' : undefined">
              {{ chunk.hasEmbedding ? '已向量化' : '未向量化' }}
            </Tag>
          </div>
          <pre class="chunk-text">{{ chunk.chunkText }}</pre>
        </div>
        <Empty v-if="!chunksLoading && !chunks.length" description="暂无分块（索引可能未完成）"/>
      </Spin>
    </Drawer>
  </div>

  <Result v-else status="warning" title="请先选择项目"/>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'KnowledgeIndex' };
</script>

<script setup lang="ts">
import {onBeforeUnmount, onMounted, ref} from 'vue';
import {
  AddOutline,
  CloudUploadOutline,
  CreateOutline,
  ListOutline,
  RefreshOutline,
  TrashOutline,
} from '@vicons/ionicons5';
import {
  App,
  Button,
  Card,
  Drawer,
  Empty,
  Input,
  Popconfirm,
  Result,
  Space,
  Spin,
  Table,
  Tag,
  Tooltip,
  Upload,
} from 'antdv-next';
import {useRouter} from 'vue-router';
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

const projectStore = useProjectStore();
const router = useRouter();
const {message} = App.useApp();

async function handleRebuildAll() {
    try {
        const res: any = await rebuildAllKnowledge();
        message.success(res.msg || '已触发全量重建');
        loadData();
    } catch (e: any) {
        message.error(e?.msg || '重建失败');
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

const STATUS_TAG_COLOR: Record<string, string | undefined> = {PENDING: undefined, INDEXING: 'blue', READY: 'green', FAILED: 'red'};
function statusTagColor(status: string): string | undefined {
    return STATUS_TAG_COLOR[status];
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

const columns = [
  { title: '标题', key: 'title', width: 220 },
  { title: '类型', key: 'docType', width: 80 },
  { title: '索引状态', key: 'indexStatus', width: 120 },
  { title: '分块数', key: 'chunkCount', dataIndex: 'chunkCount', width: 80, align: 'center' },
  { title: 'AI 引用', key: 'citeCount', width: 90, align: 'center' },
  { title: '更新时间', key: 'updateTime', width: 160 },
  { title: '操作', key: 'operations', width: 200, align: 'center' },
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
        message.success('上传成功，索引构建中');
        onSuccess();
        loadData();
    } catch (e) {
        onError(e);
    }
}

async function handleDelete(record: any) {
    try {
        await deleteKnowledgeDoc(record.id);
        message.success('已删除');
        loadData();
    } catch { /* 错误提示由响应拦截器统一处理 */ }
}

async function handleRebuild(record: any) {
    try {
        await rebuildKnowledgeIndex(record.id);
        message.success('已触发重建');
        loadData();
    } catch { /* 错误提示由响应拦截器统一处理 */ }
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
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
  box-sizing: border-box;
  overflow-y: auto;
}

.knowledge-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.knowledge-card :deep(.ant-card-body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.table-wrap {
  flex: 1;
  min-height: 0;
  overflow: auto;
  margin-top: 16px;
}

.toolbar {
  flex-shrink: 0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}

.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 264px;
}

.filter-label {
  width: 72px;
  flex-shrink: 0;
  font-size: 13px;
  color: var(--color-text-2);
  text-align: right;
  white-space: nowrap;
}

.filter-field :deep(.ant-input-affix-wrapper),
.filter-field :deep(.ant-input) {
  flex: 1;
  min-width: 0;
}

.chunk-card {
  border: 1px solid #e5e6eb;
  border-radius: 6px;
  padding: 8px 10px;
  margin-bottom: 10px;
}

.chunk-meta {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 12px;
  color: #86909c;
  margin-bottom: 6px;
}

.chunk-text {
  margin: 0;
  font-size: 12px;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 200px;
  overflow-y: auto;
  color: #4e5969;
}
</style>
