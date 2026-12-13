<template>
  <div class="test-plan-page" v-if="projectStore.hasProjectSelected">
    <Breadcrumb :items="['menu.qa', 'menu.qa.testPlan']"/>
    <Tabs v-model:activeKey="activeMainTab" class="plan-main-tabs">
        <!-- Tab: 测试计划列表 -->
        <TabPane key="list" :tab="$t('qa.testPlan.tab.list')">
      <div class="main-row">
        <!-- 左侧模块树 -->
        <div class="col side-col" :style="sideColStyle">
          <Card class="tree-card" size="small" variant="borderless">
            <div class="tree-scroll-wrapper">
              <ModuleTreeManager
                  ref="moduleTreeRef"
                  module-type="PLAN"
                  :root-name="$t('qa.testPlan.allPlans')"
                  :show-search="true"
                  :show-virtual-root="true"
                  :selected-keys="selectedModuleKeys"
                  default-expand-all
                  @select="handleModuleSelect"
              >
                <template #search-extra>
                  <Button type="primary" size="small" @click="handleAdd">{{ $t('qa.testPlan.createBtn') }}</Button>
                </template>
              </ModuleTreeManager>
            </div>
          </Card>
        </div>
        <div
            class="main-resizer"
            :class="{ 'is-collapsed': isSidebarCollapsed }"
            @mousedown="startResizeSidebar"
        >
          <div v-if="isSidebarCollapsed" class="sidebar-expand-btn">
            <IconRight class="sidebar-expand-icon" />
          </div>
          <span v-else class="resizer-line" />
        </div>
        <!-- 右侧列表 -->
        <div class="col content-col">
          <Card class="list-card" variant="borderless">
          <div class="plan-main">

      <!-- 筛选区 -->
      <Row :wrap="true" :gutter="[16, 12]" align="center" class="filter-grid" :style="{ margin: '0 0 16px' }">
        <Col flex="280px">
          <div class="filter-field">
            <label class="filter-label">{{ $t('qa.testPlan.name') }}</label>
            <Input v-model:value="searchKeyword" :placeholder="$t('qa.testPlan.name')" allow-clear />
          </div>
        </Col>
        <Col flex="280px">
          <div class="filter-field">
            <label class="filter-label">{{ $t('qa.testPlan.status') }}</label>
            <Select v-model:value="searchStatus" :placeholder="$t('qa.testPlan.status')" :options="statusOptions" allow-clear />
          </div>
        </Col>
        <Col flex="auto">
          <div class="filter-actions">
            <Button type="primary" :loading="loading" @click="handleSearch">{{ $t('qa.common.search') }}</Button>
            <Button @click="handleReset">{{ $t('qa.common.reset') }}</Button>
          </div>
        </Col>
      </Row>

      <div class="table-wrapper">
      <Table
          :data-source="planList"
          :columns="columns"
          :loading="loading"
          :pagination="paginationConfig"
          row-key="id"
          :scroll="{ x: 'max-content', y: tableScrollY }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'planName'">
            <Tooltip :title="record.planName">
              <span class="plan-name-link" @click="handleViewDetail(record)">{{ record.planName }}</span>
            </Tooltip>
          </template>
          <template v-else-if="column.key === 'status'">
            <Tag :color="statusColor(record.status)" size="small">{{ statusText(record.status) }}</Tag>
          </template>
          <template v-else-if="column.key === 'createUserName'">{{ record.createUserName || '-' }}</template>
          <template v-else-if="column.key === 'passRate'">
            <Progress
              v-if="record.caseCount > 0"
              :percent="Number(record.passRate) || 0"
              size="small"
              :stroke-width="8"
              :style="{ width: '100%' }"
            />
            <span v-else style="color: #86909c;">-</span>
          </template>
          <template v-else-if="column.key === 'execResult'">
            <Tag v-if="record.execResult && record.execResult !== 'NONE'" :color="execResultColor(record.execResult)" size="small">
              <component :is="execResultIcon(record.execResult)" style="margin-right: 4px" />
              {{ execResultText(record.execResult) }}
            </Tag>
            <span v-else style="color: #86909c;">-</span>
          </template>
          <template v-else-if="column.key === 'caseCount'">{{ record.caseCount ?? 0 }}</template>
          <template v-else-if="column.key === 'tags'">
            <template v-if="record.tags">
              <Tag v-for="tag in String(record.tags).split(',').filter(Boolean)" :key="tag" size="small" style="margin-right: 4px">{{ tag }}</Tag>
            </template>
            <span v-else style="color: #86909c;">-</span>
          </template>
          <template v-else-if="column.key === 'moduleName'">{{ record.moduleName || '-' }}</template>
          <template v-else-if="column.key === 'actions'">
            <Space :size="0">
              <Button
                  v-for="op in visibleOps(record)"
                  :key="op.key"
                  type="text"
                  size="small"
                  :danger="op.danger"
                  @click="op.handler(record)"
              >
                {{ op.label }}
              </Button>
              <Dropdown v-if="overflowOps(record).length" trigger="click" :menu="overflowMenu(record)">
                <Button type="text" size="small" @click.stop>
                  ...
                </Button>
              </Dropdown>
            </Space>
          </template>
        </template>
      </Table>
      </div>
          </div>
          </Card>
        </div>
      </div>
        </TabPane>

        <!-- Tab: 测试计划报告 -->
        <TabPane key="report" :tab="$t('qa.testPlan.tab.report')">
          <Card class="list-card" variant="borderless">
          <Row class="list-toolbar" justify="space-between" align="center" :style="{ marginBottom: '12px' }">
            <div class="search-items">
              <div class="search-item">
                <span class="search-label">{{ $t('qa.testPlan.report.name') }}</span>
                <Input v-model:value="reportKeyword" :placeholder="$t('qa.testPlan.report.searchPlaceholder')" allow-clear class="search-control" @change="loadReportList" />
              </div>
            </div>
          </Row>
          <Table
              :data-source="reportList"
              :columns="reportColumns"
              :loading="reportLoading"
              :pagination="reportPaginationConfig"
              bordered
              row-key="id"
              :scroll="{ x: 'max-content', y: tableScrollY }"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'reportName'">
                <Tooltip :title="record.reportName">
                  <span class="plan-name-link" @click="handleViewReport(record)">{{ record.reportName }}</span>
                </Tooltip>
              </template>
              <template v-else-if="column.key === 'reportType'">{{ record.reportType === 'PLAN' ? $t('qa.testPlan.report.typePlan') : record.reportType || '-' }}</template>
              <template v-else-if="column.key === 'reportExecResult'">
                <Tag v-if="record.execResult && record.execResult !== 'NONE'" :color="execResultColor(record.execResult)" size="small">
                  <component :is="execResultIcon(record.execResult)" style="margin-right: 4px" />
                  {{ execResultText(record.execResult) }}
                </Tag>
                <span v-else style="color: #86909c;">-</span>
              </template>
              <template v-else-if="column.key === 'reportPassRate'">{{ record.passRate != null ? (record.passRate + '%') : '-' }}</template>
              <template v-else-if="column.key === 'triggerType'">
                <Tag size="small" :color="record.triggerType === 'AUTO' ? 'blue' : 'default'">{{ record.triggerType === 'AUTO' ? $t('qa.testPlan.report.triggerAuto') : $t('qa.testPlan.report.triggerManual') }}</Tag>
              </template>
              <template v-else-if="column.key === 'reportCreateUserName'">{{ record.createUserName || (record.triggerType === 'AUTO' ? $t('qa.testPlan.report.system') : '-') }}</template>
              <template v-else-if="column.key === 'reportActions'">
                <Space>
                  <Tooltip :title="$t('qa.testPlan.report.exportPdf')">
                    <Button type="text" size="small" @click="handleExportReport(record)">
                      <template #icon><IconDownload /></template>
                    </Button>
                  </Tooltip>
                  <Popconfirm :title="$t('qa.testPlan.report.deleteConfirm')" @confirm="handleDeleteReport(record.id)">
                    <Button type="text" size="small" danger>
                      <template #icon><IconDelete /></template>
                    </Button>
                  </Popconfirm>
                </Space>
              </template>
            </template>
          </Table>
          </Card>
        </TabPane>
      </Tabs>

    <!-- 新增/编辑弹窗 -->
    <Modal
        v-model:open="modalVisible"
        :title="modalTitle"
        :width="560"
        @ok="handleSave"
        @cancel="handleModalCancel"
        :mask-closable="false"
    >
      <Form :model="formData" layout="vertical">
        <FormItem :label="$t('qa.testPlan.name')" required>
          <Input v-model:value="formData.planName" :placeholder="$t('qa.testPlan.namePlaceholder')"/>
        </FormItem>
        <FormItem :label="$t('qa.testPlan.module')">
          <TreeSelect
              v-model:value="formData.moduleId"
              :tree-data="moduleTreeData"
              :field-names="{ label: 'moduleName', value: 'id', children: 'children' }"
              allow-clear
              :placeholder="$t('qa.testPlan.modulePlaceholder')"
              style="width: 100%"
          />
        </FormItem>
        <FormItem :label="$t('qa.testPlan.description')">
          <TextArea v-model:value="formData.description" :auto-size="{ minRows: 3 }" :placeholder="$t('qa.testPlan.descPlaceholder')"/>
        </FormItem>
        <FormItem :label="$t('qa.testPlan.tags')">
          <Select
              v-model:value="formData.tags"
              mode="tags"
              :options="[]"
              :placeholder="$t('qa.testPlan.tagsPlaceholder')"
              allow-clear
              style="width: 100%"
          />
        </FormItem>
        <FormItem :label="$t('qa.testPlan.status')">
          <Select v-model:value="formData.status" :options="statusOptions" />
        </FormItem>
        <Row :gutter="16">
          <Col :span="12">
            <FormItem :label="$t('qa.testPlan.startTime')">
              <DatePicker v-model:value="formData.startTime" show-time value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%;"/>
            </FormItem>
          </Col>
          <Col :span="12">
            <FormItem :label="$t('qa.testPlan.endTime')">
              <DatePicker v-model:value="formData.endTime" show-time value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%;"/>
            </FormItem>
          </Col>
        </Row>
      </Form>
    </Modal>
  </div>
  <NoProjectPlaceholder v-else />
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'TestPlan' };
</script>

<script setup lang="ts">
import {ref, computed, onMounted, onBeforeUnmount, watch, nextTick, h} from 'vue';
import {useRouter} from 'vue-router';
import {useI18n} from 'vue-i18n';
import {
  App,
  Button,
  Card,
  Col,
  DatePicker,
  Dropdown,
  Form,
  FormItem,
  Input,
  Modal,
  Popconfirm,
  Progress,
  Row,
  Select,
  Space,
  Table,
  TabPane,
  Tabs,
  Tag,
  TextArea,
  Tooltip,
  TreeSelect,
} from 'antdv-next';
import {IconDelete, IconDownload, IconRight} from '@/ui/icons';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import NoProjectPlaceholder from '@/components/no-project-placeholder/index.vue';
import ModuleTreeManager from '@/views/qa/components/ModuleTreeManager.vue';
import {useProjectStore} from '@/store';
import {getTestPlanList, getTestPlanStats, saveTestPlan, updateTestPlan, deleteTestPlan, getTestPlanDetail, addCasesToPlan, getQaModuleTree, getPlanReportList, deletePlanReport} from '@/api/MyApi/qa';
import {useDirtyGuard, confirmIfDirty} from '@/hooks/useDirtyGuard';

const router = useRouter();
const projectStore = useProjectStore();
const {t} = useI18n();
const {message, modal} = App.useApp();

const loading = ref(false);
const activeMainTab = ref('list');
const planList = ref<any[]>([]);
const searchKeyword = ref('');
const searchStatus = ref('');
const searchModuleId = ref<number | undefined>(undefined);
const selectedModuleKeys = ref<(string | number)[]>([]);
const moduleTreeRef = ref<any>(null);
const moduleOptions = ref<any[]>([]);
const pagination = ref({ current: 1, pageSize: 10, total: 0 });

const statsData = ref({ total: 0, running: 0, completed: 0, draft: 0 });

const statusOptions = computed(() => [
  { value: 'DRAFT', label: t('qa.testPlan.status.draft') },
  { value: 'READY', label: t('qa.testPlan.status.ready') },
  { value: 'RUNNING', label: t('qa.testPlan.status.running') },
  { value: 'COMPLETED', label: t('qa.testPlan.status.completed') },
]);

const paginationConfig = computed(() => ({
  current: pagination.value.current,
  pageSize: pagination.value.pageSize,
  total: pagination.value.total,
  showSizeChanger: true,
  pageSizeOptions: ['10', '20', '50', '100'],
  showTotal: (n: number) => `共 ${n} 条`,
  onChange: (page: number, size: number) => {
    if (size !== pagination.value.pageSize) {
      handlePageSizeChange(size);
    } else {
      handlePageChange(page);
    }
  },
}));

// ===== 左侧目录树：可拖拽伸缩 + 拖拽隐藏（与用例列表一致） =====
const SIDEBAR_DEFAULT_WIDTH = 240;
const SIDEBAR_MIN_WIDTH = 200;
const SIDEBAR_MAX_WIDTH = 480;
const SIDEBAR_COLLAPSE_THRESHOLD = 20;

const windowWidth = ref(window.innerWidth);
const windowHeight = ref(window.innerHeight);
const sidebarWidth = ref(SIDEBAR_DEFAULT_WIDTH);
// 窄屏（<992px）默认折叠侧栏，把空间让给列表
const isSidebarCollapsed = ref(window.innerWidth < 992);
const lastSidebarWidth = ref(SIDEBAR_DEFAULT_WIDTH);

const tableScrollY = computed(() => Math.max(240, windowHeight.value - 340));

// 侧栏最大宽度跟随浏览器窗口：不超过窗口的 40%，避免小屏下树把列表挤没
const sidebarMaxWidth = computed(() =>
    Math.max(SIDEBAR_MIN_WIDTH, Math.min(SIDEBAR_MAX_WIDTH, Math.floor(windowWidth.value * 0.4)))
);

const sideColStyle = computed(() => ({
  width: isSidebarCollapsed.value ? '0px' : `${sidebarWidth.value}px`,
  overflow: 'hidden',
}));

const collapseSidebar = () => {
  if (!isSidebarCollapsed.value) {
    lastSidebarWidth.value = Math.max(sidebarWidth.value, SIDEBAR_MIN_WIDTH);
  }
  isSidebarCollapsed.value = true;
  sidebarWidth.value = 0;
};

const expandSidebar = () => {
  isSidebarCollapsed.value = false;
  const expandedWidth = Math.round((lastSidebarWidth.value || SIDEBAR_DEFAULT_WIDTH) * 1.25);
  sidebarWidth.value = Math.min(expandedWidth, sidebarMaxWidth.value);
};

const handleWindowResize = () => {
  windowWidth.value = window.innerWidth;
  windowHeight.value = window.innerHeight;
};
onMounted(() => window.addEventListener('resize', handleWindowResize));
onBeforeUnmount(() => window.removeEventListener('resize', handleWindowResize));

// 窗口尺寸变化时：收窄侧栏不超过动态上限；窄屏自动折叠侧栏
watch(windowWidth, (w) => {
  if (sidebarWidth.value > sidebarMaxWidth.value) {
    sidebarWidth.value = sidebarMaxWidth.value;
  }
  if (w < 992 && !isSidebarCollapsed.value) {
    collapseSidebar();
  }
});

const startResizeSidebar = (e: MouseEvent) => {
  const startX = e.clientX;
  const wasCollapsed = isSidebarCollapsed.value;
  const startWidth = wasCollapsed ? 0 : sidebarWidth.value;
  let moved = false;

  const onMove = (ev: MouseEvent) => {
    if (Math.abs(ev.clientX - startX) > 3) moved = true;
    if (wasCollapsed) {
      isSidebarCollapsed.value = false;
    }
    const newWidth = startWidth + ev.clientX - startX;
    sidebarWidth.value = Math.min(Math.max(newWidth, 0), sidebarMaxWidth.value);
  };

  const onUp = () => {
    document.removeEventListener('mousemove', onMove);
    document.removeEventListener('mouseup', onUp);
    document.body.style.userSelect = '';

    if (!moved && wasCollapsed) {
      expandSidebar();
      return;
    }

    if (sidebarWidth.value <= SIDEBAR_COLLAPSE_THRESHOLD) {
      collapseSidebar();
    } else if (sidebarWidth.value < SIDEBAR_MIN_WIDTH) {
      sidebarWidth.value = SIDEBAR_MIN_WIDTH;
    }
  };

  document.addEventListener('mousemove', onMove);
  document.addEventListener('mouseup', onUp);
  document.body.style.userSelect = 'none';
};

const modalVisible = ref(false);
const modalTitle = ref('');
const formData = ref<any>({});
const initialFormData = ref('');
const isEdit = ref(false);

// 统计卡片：后端全项目口径聚合，不再只数当前页
const loadStats = async () => {
  if (!projectStore.getProjectId) return;
  try {
    const res: any = await getTestPlanStats(projectStore.getProjectId);
    if (res.code === 200 && res.data) {
      statsData.value = { total: 0, running: 0, completed: 0, draft: 0, ...res.data };
    }
  } catch (e) {
    console.error(e);
  }
};

const loadData = async () => {
  if (!projectStore.getProjectId) return;
  loading.value = true;
  try {
    const res: any = await getTestPlanList(
        projectStore.getProjectId,
        searchKeyword.value || undefined,
        searchStatus.value || undefined,
        searchModuleId.value,
        pagination.value.current,
        pagination.value.pageSize
    );
    planList.value = res.data?.records || [];
    pagination.value.total = res.data?.total || 0;
    loadStats();
  } catch (e) {
    console.error(e);
  } finally {
    loading.value = false;
  }
};

const handleSearch = () => {
  pagination.value.current = 1;
  loadData();
};

const handleReset = () => {
  searchKeyword.value = '';
  searchStatus.value = '';
  pagination.value.current = 1;
  loadData();
};

const handlePageChange = (page: number) => {
  pagination.value.current = page;
  loadData();
};

const handlePageSizeChange = (pageSize: number) => {
  pagination.value.pageSize = pageSize;
  pagination.value.current = 1;
  loadData();
};

const handleAdd = () => {
  isEdit.value = false;
  modalTitle.value = t('qa.testPlan.modal.create');
  formData.value = {
    projectId: projectStore.getProjectId,
    status: 'DRAFT',
    tags: [],
  };
  loadModuleOptions();
  modalVisible.value = true;
  nextTick(() => { initialFormData.value = JSON.stringify(formData.value); });
};

const handleEdit = (record: any) => {
  isEdit.value = true;
  modalTitle.value = t('qa.testPlan.modal.edit');
  formData.value = {...record, tags: record.tags ? String(record.tags).split(',').filter(Boolean) : []};
  loadModuleOptions();
  modalVisible.value = true;
  nextTick(() => { initialFormData.value = JSON.stringify(formData.value); });
};

const handleSave = async () => {
  if (!formData.value.planName || formData.value.planName.trim() === '') {
    message.warning(t('qa.testPlan.namePlaceholder'));
    return;
  }
  try {
    const payload = {...formData.value};
    if (Array.isArray(payload.tags)) payload.tags = payload.tags.join(',');
    const api = isEdit.value ? updateTestPlan : saveTestPlan;
    const res: any = await api(payload);
    if (res.code === 200) {
      message.success(t('qa.testPlan.saveSuccess'));
      modalVisible.value = false;
      if (!isEdit.value && res.data?.id) {
        // 新建计划后自动跳转详情页（对标 MeterSphere v3）
        router.push({ name: 'TestPlanDetail', params: { planId: res.data.id } });
      } else {
        await loadData();
      }
    }
  } catch (e) {
    console.error(e);
  }
};

const handleModalCancel = () => {
  confirmIfDirty(JSON.stringify(formData.value) !== initialFormData.value, () => { modalVisible.value = false; });
};

useDirtyGuard(() => modalVisible.value && JSON.stringify(formData.value) !== initialFormData.value);

const handleCopy = async (record: any) => {
  try {
    // 获取计划详情（含关联用例）
    const detailRes: any = await getTestPlanDetail(record.id);
    if (detailRes.code !== 200 || !detailRes.data?.plan) {
      message.error(t('qa.testPlan.loadDetailFail'));
      return;
    }
    const sourcePlan = detailRes.data.plan;
    const sourceCases = detailRes.data.cases || [];
    // 构造新计划对象
    const newPlan = {
      projectId: sourcePlan.projectId,
      planName: `${sourcePlan.planName}${t('qa.testPlan.copySuffix')}`,
      description: sourcePlan.description,
      status: 'DRAFT',
      startTime: null,
      endTime: null,
    };
    const createRes: any = await saveTestPlan(newPlan);
    if (createRes.code !== 200 || !createRes.data?.id) {
      message.error(t('qa.testPlan.copyFail'));
      return;
    }
    const newPlanId = createRes.data.id;
    // 复制关联用例
    if (sourceCases.length > 0) {
      const caseIds = sourceCases.map((c: any) => c.testCaseId);
      await addCasesToPlan(newPlanId, caseIds);
    }
    message.success(t('qa.testPlan.copySuccess'));
    await loadData();
  } catch (e) {
    console.error(e);
    message.error(t('qa.testPlan.copyFail'));
  }
};

const handleDelete = async (id: number) => {
  try {
    const res: any = await deleteTestPlan(id);
    if (res.code === 200) {
      message.success(t('qa.testPlan.deleteSuccess'));
      await loadData();
    }
  } catch (e) {
    console.error(e);
  }
};

const handleViewDetail = (record: any) => {
  router.push({ name: 'TestPlanDetail', params: { planId: record.id } });
};

// 执行：进入用例执行页
const handleExecute = (record: any) => {
  router.push({ name: 'TestPlanExecute', params: { planId: record.id } });
};

// 删除（更多下拉内，用 Modal 确认）
const handleDeleteConfirm = (id: number) => {
  modal.confirm({
    title: t('qa.testPlan.deleteTitle'),
    content: t('qa.testPlan.deleteConfirm'),
    okText: t('qa.common.delete'),
    cancelText: t('qa.common.cancel'),
    onOk: async () => { await handleDelete(id); },
  });
};

// 主表列定义
const columns = computed(() => [
  { title: t('qa.testPlan.code'), dataIndex: 'planCode', key: 'planCode', width: 100, align: 'center' as const, ellipsis: true },
  { title: t('qa.testPlan.name'), key: 'planName', width: 260, ellipsis: true },
  { title: t('qa.testPlan.status'), key: 'status', width: 90, align: 'center' as const },
  { title: t('qa.testPlan.creator'), key: 'createUserName', width: 100, align: 'center' as const, ellipsis: true },
  { title: t('qa.testPlan.passRate'), key: 'passRate', width: 130, align: 'center' as const },
  { title: t('qa.testPlan.execResult'), key: 'execResult', width: 100, align: 'center' as const },
  { title: t('qa.testPlan.caseCount'), key: 'caseCount', width: 80, align: 'center' as const },
  { title: t('qa.testPlan.tags'), dataIndex: 'tags', key: 'tags' },
  { title: t('qa.testPlan.module'), key: 'moduleName', width: 120, ellipsis: true },
  { title: t('qa.testPlan.createTime'), dataIndex: 'createTime', key: 'createTime', width: 180, ellipsis: true, align: 'center' as const },
  { title: t('qa.common.operation'), key: 'actions', width: 200, fixed: 'right' as const, align: 'center' as const },
]);

// 操作列：统一文字按钮，前 2 个常显，第 3 个起收入「更多」下拉
interface TestPlanOp {
  key: string;
  label: string;
  danger?: boolean;
  permission?: string;
  handler: (record: any) => void;
}
const opsFor = (record: any): TestPlanOp[] => [
  { key: 'execute', label: t('qa.testPlan.execute'), permission: 'qa:testplan:execute', handler: handleExecute },
  { key: 'edit', label: t('qa.testPlan.action.edit'), permission: 'qa:testplan:update', handler: handleEdit },
  { key: 'copy', label: t('qa.testPlan.action.copy'), permission: 'qa:testplan:create', handler: handleCopy },
  { key: 'delete', label: t('qa.common.delete'), danger: true, permission: 'qa:testplan:delete', handler: (record) => handleDeleteConfirm(record.id) },
];
const visibleOps = (record: any) => opsFor(record).slice(0, 2);
const overflowOps = (record: any) => opsFor(record).slice(2);
const overflowMenu = (record: any) => ({
  items: overflowOps(record).map((op) => ({
    key: op.key,
    label: h('span', op.danger ? { style: 'color: #f53f3f' } : {}, op.label),
    onClick: () => op.handler(record),
  })),
});

// 执行结果汇总展示：NONE 显示 -
const execResultText = (r: string) => ({
  ALL_PASS: t('qa.testPlan.result.pass'), NOT_PASS: t('qa.testPlan.result.notPass'),
} as Record<string, string>)[r] || '-';
const execResultColor = (r: string) => ({
  ALL_PASS: 'green', NOT_PASS: 'red',
} as Record<string, string>)[r] || 'default';
const execResultIcon = (r: string) => ({
  ALL_PASS: 'icon-check-circle-fill', NOT_PASS: 'icon-close-circle-fill',
} as Record<string, string>)[r] || 'icon-clock-circle';

// ===== 报告列表 tab =====
const reportList = ref<any[]>([]);
const reportLoading = ref(false);
const reportKeyword = ref('');
const reportPagination = ref({ current: 1, pageSize: 10, total: 0 });

const reportPaginationConfig = computed(() => ({
  current: reportPagination.value.current,
  pageSize: reportPagination.value.pageSize,
  total: reportPagination.value.total,
  showSizeChanger: false,
  showTotal: (n: number) => `共 ${n} 条`,
  onChange: (page: number) => handleReportPageChange(page),
}));

const reportColumns = computed(() => [
  { title: t('qa.testPlan.report.name'), key: 'reportName', width: 260, ellipsis: true },
  { title: t('qa.testPlan.report.type'), key: 'reportType', width: 100, align: 'center' as const, ellipsis: true },
  { title: t('qa.testPlan.name'), dataIndex: 'planName', key: 'planName', width: 200, ellipsis: true },
  { title: t('qa.testPlan.execResult'), key: 'reportExecResult', width: 100, align: 'center' as const },
  { title: t('qa.testPlan.passRate'), key: 'reportPassRate', width: 90, align: 'center' as const },
  { title: t('qa.testPlan.report.triggerType'), key: 'triggerType', width: 100, align: 'center' as const },
  { title: t('qa.testPlan.creator'), key: 'reportCreateUserName', width: 100, align: 'center' as const, ellipsis: true },
  { title: t('qa.testPlan.createTime'), dataIndex: 'createTime', key: 'createTime', width: 160, ellipsis: true, align: 'center' as const },
  { title: t('qa.common.operation'), key: 'reportActions', width: 120, fixed: 'right' as const, align: 'center' as const },
]);

const loadReportList = async () => {
  if (!projectStore.getProjectId) return;
  reportLoading.value = true;
  try {
    const res: any = await getPlanReportList(projectStore.getProjectId, reportKeyword.value || undefined, reportPagination.value.current, reportPagination.value.pageSize);
    reportList.value = res.data?.records || [];
    reportPagination.value.total = res.data?.total || 0;
  } catch (e) {
    console.error(e);
  } finally {
    reportLoading.value = false;
  }
};

const handleReportPageChange = (page: number) => {
  reportPagination.value.current = page;
  loadReportList();
};

const handleViewReport = (record: any) => {
  router.push({ name: 'TestPlanReportDetail', params: { id: record.id } });
};

// 导出：跳详情页并自动触发打印
const handleExportReport = (record: any) => {
  router.push({ name: 'TestPlanReportDetail', params: { id: record.id }, query: { print: '1' } });
};

const handleDeleteReport = async (id: number) => {
  try {
    const res: any = await deletePlanReport(id);
    if (res.code === 200) {
      message.success(t('qa.testPlan.deleteSuccess'));
      await loadReportList();
    }
  } catch (e) {
    console.error(e);
  }
};

// 切到报告 tab 时加载
watch(activeMainTab, (key) => {
  if (key === 'report') loadReportList();
});

const handleModuleSelect = (selectedKeys: any[], nodeData: any) => {
  selectedModuleKeys.value = selectedKeys;
  const id = Number(nodeData?.id ?? 0);
  searchModuleId.value = id === 0 ? undefined : id;
  pagination.value.current = 1;
  loadData();
};

const loadModuleOptions = async () => {
  if (!projectStore.getProjectId) return;
  try {
    const res: any = await getQaModuleTree(projectStore.getProjectId, 'PLAN');
    moduleOptions.value = res.data || [];
  } catch (e) {
    console.error(e);
  }
};

const moduleTreeData = computed(() => moduleOptions.value);

const statusColor = (status: string) => {
  const map: Record<string, string> = { DRAFT: 'default', READY: 'blue', RUNNING: 'gold', COMPLETED: 'green' };
  return map[status] || 'default';
};

const statusText = (status: string) => {
  const map: Record<string, string> = { DRAFT: t('qa.testPlan.status.draft'), READY: t('qa.testPlan.status.ready'), RUNNING: t('qa.testPlan.status.running'), COMPLETED: t('qa.testPlan.status.completed') };
  return map[status] || status;
};

onMounted(() => {
  loadData();
});

watch(
    () => projectStore.getProjectId,
    (newId) => {
      if (newId) {
        loadData();
        moduleTreeRef.value?.loadData?.();
      }
    },
    {immediate: true}
);
</script>

<style scoped lang="less">
.test-plan-page {
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
}

.list-card {
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.list-card :deep(.ant-card-body) {
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

// tabs 链条向内容区传递高度（与用例列表一致）
.plan-main-tabs {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.plan-main-tabs :deep(.ant-tabs-nav) {
  flex-shrink: 0;
  margin-bottom: 0;
  padding: 0 16px;
  background: var(--ant-color-bg-container);
  border-radius: 8px 8px 0 0;
  border-bottom: 1px solid var(--ant-color-border-secondary);
}

.plan-main-tabs :deep(.ant-tabs-body-holder) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.plan-main-tabs :deep(.ant-tabs-body) {
  flex: 1;
  min-height: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.plan-main-tabs :deep(.ant-tabs-content) {
  height: 100%;
  min-height: 0;
  padding-top: 0;
  overflow: hidden;
}

.plan-main-tabs :deep(.ant-tabs-content:not(.ant-tabs-content-hidden)) {
  display: flex;
  flex-direction: column;
}

// ===== 左右分栏 + 伸缩分隔条（与用例列表一致） =====
.main-row {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.col {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.side-col {
  flex-shrink: 0;
  transition: none;
}

.content-col {
  flex: 1;
  min-width: 0;
}

.tree-card {
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.tree-card :deep(.ant-card-body) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.tree-scroll-wrapper {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.main-resizer {
  flex-shrink: 0;
  width: 6px;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: col-resize;
  background: transparent;
  user-select: none;
}

.main-resizer.is-collapsed {
  width: 4px;
  cursor: col-resize;
  background: transparent;
  border-right: 1px solid var(--color-border-2);
  position: relative;
}

.sidebar-expand-btn {
  position: absolute;
  left: 4px;
  top: 50%;
  transform: translateY(-50%);
  width: 20px;
  height: 48px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--color-bg-2);
  border: 1px solid var(--color-border-2);
  border-left: none;
  border-radius: 0 4px 4px 0;
  cursor: pointer;
  z-index: 10;
}

.sidebar-expand-btn:hover {
  background: var(--color-fill-2);
}

.sidebar-expand-icon {
  color: rgb(var(--primary-6));
  font-size: 14px;
}

.main-resizer:hover .resizer-line,
.main-resizer:active .resizer-line {
  background: rgb(var(--primary-6));
}

.resizer-line {
  width: 2px;
  height: 24px;
  border-radius: 1px;
  background: var(--color-border-2);
}

.plan-main {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
}

.list-toolbar {
  flex-wrap: wrap;
}

.search-items {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.search-item {
  display: grid;
  grid-template-columns: 88px 180px;
  align-items: center;
  gap: 8px;
  width: 276px;
  flex-shrink: 0;
}

.search-label {
  width: 88px;
  color: var(--color-text-2);
  font-size: 14px;
  white-space: nowrap;
  text-align: right;
  overflow: hidden;
  text-overflow: ellipsis;
}

.search-control {
  width: 180px;
  min-width: 180px;
  max-width: 180px;
  flex-shrink: 0;
}

.filter-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}

.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;

  :deep(.ant-input),
  :deep(.ant-select) {
    flex: 1;
    min-width: 0;
  }
}

.filter-label {
  width: 72px;
  flex-shrink: 0;
  font-size: 13px;
  color: var(--color-text-2);
  text-align: right;
  white-space: nowrap;
}

.filter-actions {
  display: flex;
  gap: 8px;
  align-items: center;

  :deep(.ant-btn) {
    min-width: 72px;
  }
}

.table-wrapper {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.text-ellipsis {
  display: inline-block;
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.plan-name-link {
  color: rgb(var(--primary-6));
  cursor: pointer;
}
.plan-name-link:hover {
  color: rgb(var(--link-color-hover));
}
.stat-card {
  padding: 10px 16px;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s;
  border: 1px solid transparent;
}
.stat-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
}
.stat-number {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.2;
}
.stat-label {
  font-size: 12px;
  margin-top: 2px;
  opacity: 0.8;
}
.stat-total {
  background: #e8f4ff;
  color: rgb(var(--primary-6));
}
.stat-total:hover {
  border-color: rgb(var(--primary-6));
}
.stat-running {
  background: #fff7e8;
  color: #ff7d00;
}
.stat-running:hover {
  border-color: #ff7d00;
}
.stat-completed {
  background: #e8ffea;
  color: #00b42a;
}
.stat-completed:hover {
  border-color: #00b42a;
}
.stat-draft {
  background: #f2f3f5;
  color: #86909c;
}
.stat-draft:hover {
  border-color: #86909c;
}
</style>
