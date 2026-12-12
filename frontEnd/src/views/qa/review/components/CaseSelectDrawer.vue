<template>
  <Drawer
    :open="visible"
    :width="fullScreen ? '100%' : 1100"
    :styles="{ body: { overflow: 'hidden' } }"
    :mask-closable="true"
    @close="handleClose"
  >
    <template #title>
      <div class="drawer-title-wrap">
        <span>{{ $t('qa.review.linkCases') }}</span>
        <Button type="text" size="small" class="fullscreen-btn" @click="fullScreen = !fullScreen">
          <template #icon>
            <icon-fullscreen v-if="!fullScreen" />
            <icon-fullscreen-exit v-else />
          </template>
        </Button>
      </div>
    </template>
    <div class="case-select-body">
      <!-- 左侧用例模块树 -->
      <div class="case-select-side">
        <InputSearch
          v-model:value="moduleKeyword"
          :placeholder="$t('qa.review.searchModule')"
          style="margin-bottom: 8px"
          size="small"
        />
        <div class="case-select-tree-scroll">
          <Tree
            :tree-data="filteredModuleTree"
            :field-names="{ key: 'id', title: 'moduleName', children: 'children' }"
            :default-expand-all="true"
            :selected-keys="selectedModuleKeys"
            @select="onTreeSelect"
          >
            <template #titleRender="nodeData">
              <span>{{ nodeData.moduleName }}</span>
              <span v-if="nodeData.id !== 0" style="color: #86909c; margin-left: 4px;">[{{ nodeData.caseCount ?? 0 }}]</span>
            </template>
          </Tree>
        </div>
      </div>

      <!-- 右侧用例列表 -->
      <div class="case-select-main">
        <div class="case-select-toolbar">
          <InputSearch
            v-model:value="searchKeyword"
            :placeholder="$t('qa.review.searchCase')"
            allow-clear
            style="width: 240px"
            @search="handleSearch"
          />
          <span class="selected-count">{{ $t('qa.review.selectedCount', { count: tempSelectedIds.length }) }}</span>
        </div>

        <Table
          :data-source="caseList"
          :columns="columns"
          :loading="loading"
          :pagination="paginationConfig"
          :row-selection="rowSelection"
          row-key="id"
          size="small"
          :scroll="{ y: 420 }"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'priority'">
              <span class="cell-with-icon">
                <icon-star-fill :size="14" class="icon-priority" />
                {{ record.priority || '-' }}
              </span>
            </template>
            <template v-else-if="column.key === 'finalResult'">
              <span class="cell-with-icon">
                <icon-check-circle-fill v-if="record.finalResult === 'PASS'" :size="14" class="icon-pass" />
                <icon-close-circle-fill v-else-if="record.finalResult === 'REJECT'" :size="14" class="icon-reject" />
                <icon-exclamation-circle-fill v-else :size="14" class="icon-pending" />
                <span v-if="record.finalResult === 'PASS'" class="text-pass">{{ $t('qa.review.casePassed') }}</span>
                <span v-else-if="record.finalResult === 'REJECT'" class="text-reject">{{ $t('qa.review.resultReject') }}</span>
                <span v-else class="text-pending">{{ $t('qa.review.notReviewed') }}</span>
              </span>
            </template>
            <template v-else-if="column.key === 'execResult'">
              <span class="cell-with-icon">
                <icon-info-circle-fill :size="14" class="icon-pending" />
                <span class="text-pending">-</span>
              </span>
            </template>
            <template v-else-if="column.key === 'tags'">
              <template v-if="record.tags">
                <Tag v-for="tag in String(record.tags).split(',').filter(Boolean)" :key="tag" size="small">{{ tag }}</Tag>
              </template>
              <span v-else style="color: #86909c;">-</span>
            </template>
          </template>
        </Table>
      </div>
    </div>

    <template #footer>
      <div class="case-select-footer">
        <Space>
          <span style="color: #86909c;">{{ $t('qa.review.selectedCases', { count: tempSelectedIds.length }) }}</span>
        </Space>
        <Space>
          <Button @click="handleClose">{{ $t('qa.common.cancel') }}</Button>
          <Button type="primary" @click="handleConfirm">{{ $t('qa.review.confirm') }}</Button>
        </Space>
      </div>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ref, watch, computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { Button, Drawer, InputSearch, Space, Table, Tag, Tree } from 'antdv-next';
import { getTestCaseList, getQaModuleTree } from '@/api/MyApi/qa';

const { t } = useI18n();

const props = defineProps<{
  visible: boolean;
  projectId?: number;
  selectedIds?: number[];
  excludeIds?: number[];
  excludePlanId?: number;
}>();

const emit = defineEmits<{
  (e: 'update:visible', val: boolean): void;
  (e: 'confirm', cases: any[]): void;
}>();

const loading = ref(false);
const fullScreen = ref(false);
const caseList = ref<any[]>([]);
const searchKeyword = ref('');
const searchStatus = ref<string | undefined>(undefined);
const searchModuleId = ref<number | undefined>(undefined);
const pagination = ref({ current: 1, pageSize: 20, total: 0 });

// 模块树
const moduleTree = ref<any[]>([]);
const moduleKeyword = ref('');
const selectedModuleKeys = ref<(string | number)[]>([]);

// 临时选中（打开抽屉时从 props.selectedIds 初始化，确认后才 emit）
const tempSelectedIds = ref<number[]>([]);
// 已选用例完整信息（用于确认时返回）
const tempSelectedCases = ref<Map<number, any>>(new Map());

const columns = [
  { title: t('qa.testCase.code'), dataIndex: 'caseCode', key: 'caseCode', width: 130 },
  { title: t('qa.testCase.name'), dataIndex: 'caseName', key: 'caseName', ellipsis: true },
  { title: t('qa.review.caseLevel'), key: 'priority', width: 90, align: 'center' as const },
  { title: t('qa.review.result'), key: 'finalResult', width: 100, align: 'center' as const },
  { title: t('qa.review.execResult'), key: 'execResult', width: 100, align: 'center' as const },
  { title: t('qa.review.tags'), key: 'tags', width: 120 },
  { title: t('qa.review.creator'), dataIndex: 'createUserName', key: 'createUserName', width: 100 },
  { title: t('qa.review.createTime'), dataIndex: 'createTime', key: 'createTime', width: 160 },
];

const paginationConfig = computed(() => ({
  current: pagination.value.current,
  pageSize: pagination.value.pageSize,
  total: pagination.value.total,
  showSizeChanger: true,
  showTotal: (n: number) => `共 ${n} 条`,
  onChange: (page: number, size: number) => {
    if (size !== pagination.value.pageSize) {
      pagination.value.pageSize = size;
      pagination.value.current = 1;
      loadData();
    } else {
      handlePageChange(page);
    }
  },
}));

const rowSelection = computed(() => ({
  type: 'checkbox' as const,
  selectedRowKeys: tempSelectedIds.value,
  onChange: (keys: any[], rows: any[]) => onSelectionChange(keys, rows),
}));

// 搜索过滤模块树
const filteredModuleTree = computed(() => {
  if (!moduleKeyword.value) return moduleTree.value;
  const filter = (list: any[]): any[] => {
    const result: any[] = [];
    list.forEach((item: any) => {
      if (item.moduleName?.indexOf(moduleKeyword.value) > -1) {
        result.push({ ...item });
      } else if (item.children) {
        const filtered = filter(item.children);
        if (filtered.length) result.push({ ...item, children: filtered });
      }
    });
    return result;
  };
  return filter(moduleTree.value);
});

const loadModuleTree = async () => {
  if (!props.projectId) return;
  try {
    const res: any = await getQaModuleTree(props.projectId, 'CASE');
    moduleTree.value = res.data || [];
  } catch (e) {
    console.error(e);
  }
};

const loadData = async () => {
  if (!props.projectId) return;
  loading.value = true;
  try {
    const res: any = await getTestCaseList(
      props.projectId,
      searchModuleId.value,
      undefined, undefined,
      searchKeyword.value || undefined,
      undefined,
      pagination.value.current,
      pagination.value.pageSize,
      props.excludePlanId,
      searchStatus.value || undefined
    );
    caseList.value = (res.data?.records || []).filter((c: any) => !(props.excludeIds || []).includes(c.id));
    pagination.value.total = caseList.value.length;
  } catch (e) {
    console.error(e);
  } finally {
    loading.value = false;
  }
};

const onTreeSelect = (keys: (string | number)[], info: any) => {
  handleModuleSelect(keys, info?.node?.dataRef ?? info?.node);
};

const handleModuleSelect = (keys: (string | number)[], nodeData: any) => {
  const id = Number(nodeData?.id ?? 0);
  searchModuleId.value = id === 0 ? undefined : id;
  selectedModuleKeys.value = keys;
  pagination.value.current = 1;
  loadData();
};

const handleSearch = () => {
  pagination.value.current = 1;
  loadData();
};

const handlePageChange = (page: number) => {
  pagination.value.current = page;
  loadData();
};

// 仅操作当前页：保留其他页已选，合并本页勾选/取消
const onSelectionChange = (keys: (string | number)[], rows: any[]) => {
  const pageIds = caseList.value.map((c: any) => Number(c.id));
  const pageSelected = keys.map((k) => Number(k));
  tempSelectedIds.value = tempSelectedIds.value.filter((id) => !pageIds.includes(id));
  pageSelected.forEach((id) => {
    if (!tempSelectedIds.value.includes(id)) tempSelectedIds.value.push(id);
  });
  pageIds.forEach((id) => {
    if (!pageSelected.includes(id)) tempSelectedCases.value.delete(id);
  });
  rows.forEach((r: any) => tempSelectedCases.value.set(Number(r.id), r));
};

const handleConfirm = () => {
  const cases = tempSelectedIds.value
    .map(id => tempSelectedCases.value.get(id))
    .filter(Boolean);
  emit('confirm', cases);
  emit('update:visible', false);
};

const handleClose = () => {
  emit('update:visible', false);
};

// 打开抽屉时初始化
watch(() => props.visible, (val) => {
  if (val) {
    tempSelectedIds.value = [...(props.selectedIds || [])];
    tempSelectedCases.value = new Map();
    searchKeyword.value = '';
    searchStatus.value = undefined;
    searchModuleId.value = undefined;
    selectedModuleKeys.value = [];
    pagination.value.current = 1;
    loadModuleTree();
    loadData();
  }
});

const priorityColor = (p: string) => ({ P0: 'red', P1: 'orange', P2: 'blue' } as Record<string, string>)[p] || 'default';
const caseStatusColor = (s: string) => ({ DRAFT: 'default', REVIEWING: 'gold', REVIEWED: 'green', DEPRECATED: 'red' } as Record<string, string>)[s] || 'default';
const caseStatusText = (s: string) => ({ DRAFT: t('qa.review.caseStatus.draft'), REVIEWING: t('qa.review.status.reviewing'), REVIEWED: t('qa.review.caseStatus.reviewed'), DEPRECATED: t('qa.review.caseStatus.deprecated') } as Record<string, string>)[s] || s;
</script>

<style scoped lang="less">
.drawer-title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}
.fullscreen-btn {
  margin-left: auto;
  flex-shrink: 0;
  color: var(--color-text-2);
}
.cell-with-icon {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.icon-priority { color: #ff7d00; }
.icon-pass { color: #00b42a; }
.icon-reject { color: #f53f3f; }
.icon-pending { color: #86909c; }
.text-pass { color: #00b42a; }
.text-reject { color: #f53f3f; }
.text-pending { color: #86909c; }

.case-select-body {
  display: flex;
  gap: 12px;
  height: 100%;
  min-height: 0;
}

.case-select-side {
  width: 220px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
  border-right: 1px solid var(--color-border-2);
  padding-right: 8px;
}

.case-select-tree-scroll {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.case-select-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.case-select-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;

  .selected-count {
    margin-left: auto;
    color: var(--color-text-2);
    font-size: 13px;
  }
}

.case-select-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
