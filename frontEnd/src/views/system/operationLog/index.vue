<template>
  <div class="operation-log-page">
    <Card variant="borderless" class="log-card" title="操作日志">
      <!-- 筛选栏 -->
      <div class="filter-bar">
        <div class="filter-left">
          <div class="filter-field">
            <label class="filter-label">所属模块</label>
            <Select
              v-model:value="searchModule"
              :options="moduleOptions"
              placeholder="所属模块"
              allow-clear
            />
          </div>
          <div class="filter-field">
            <label class="filter-label">操作类型</label>
            <Select
              v-model:value="searchType"
              :options="typeOptions"
              placeholder="操作类型"
              allow-clear
            />
          </div>
          <div class="filter-field">
            <label class="filter-label">对象类型</label>
            <Select
              v-model:value="searchTargetType"
              :options="targetTypeOptions"
              placeholder="对象类型"
              allow-clear
            />
          </div>
          <div class="filter-field">
            <label class="filter-label">操作人</label>
            <Select
              v-model:value="searchOperatorId"
              :options="userOptions"
              placeholder="操作人"
              allow-clear
              show-search
              :filter-option="false"
              :loading="userLoading"
              @search="handleSearchUser"
              @open-change="handleUserDropdownOpen"
            />
          </div>
          <div class="filter-field">
            <label class="filter-label">状态</label>
            <Select
              v-model:value="searchStatus"
              :options="statusOptions"
              placeholder="状态"
              allow-clear
            />
          </div>
          <div class="filter-field">
            <label class="filter-label">IP</label>
            <Input
              v-model:value="searchIp"
              placeholder="搜索IP"
              allow-clear
              @press-enter="handleSearch"
            />
          </div>
          <div class="filter-field">
            <label class="filter-label">描述</label>
            <Input
              v-model:value="searchKeyword"
              placeholder="搜索描述或对象名称"
              allow-clear
              @press-enter="handleSearch"
            />
          </div>
          <div class="filter-field filter-field-range">
            <label class="filter-label">时间</label>
            <DateRangePicker
              v-model:value="searchTimeRange"
              show-time
              format="YYYY-MM-DD HH:mm:ss"
              allow-clear
            />
          </div>
          <div class="filter-actions">
            <Button type="primary" @click="handleSearch">
              <template #icon>
                <SearchOutline class="btn-icon"/>
              </template>
              查询
            </Button>
            <Button @click="handleReset">重置</Button>
          </div>
        </div>
        <div class="filter-right">
          <Button
            danger
            :disabled="selectedIds.length === 0"
            @click="handleBatchDelete"
          >
            <template #icon>
              <TrashOutline class="btn-icon"/>
            </template>
            批量删除
          </Button>
          <Popconfirm
            title="确定清空全部操作日志吗？该操作不可恢复！"
            ok-text="清空"
            cancel-text="取消"
            @confirm="handleClear"
          >
            <Button danger>
              <template #icon>
                <BrushOutline class="btn-icon"/>
              </template>
              清空
            </Button>
          </Popconfirm>
          <Button @click="handleExport">
            <template #icon>
              <DownloadOutline class="btn-icon"/>
            </template>
            导出
          </Button>
        </div>
      </div>

      <!-- 表格 -->
      <LoadError v-if="loadError" @retry="loadList"/>
      <div v-else class="table-fill">
        <Table
          class="log-table"
          :columns="columns"
          :data-source="logList"
          :loading="loading"
          :row-key="rowKey"
          :row-selection="{ selectedRowKeys: selectedIds, onChange: handleSelectionChange, fixed: true }"
          :scroll="{ x: 1250 }"
          :pagination="pagination"
          :row-class-name="rowClassName"
          @change="handleTableChange"
        />
      </div>
    </Card>

    <!-- 详情弹窗：宽度随视口自适应，内容区限高内部滚动 -->
    <Modal
      :open="detailVisible"
      :width="detailModalWidth"
      :footer="null"
      :destroy-on-hidden="true"
      @cancel="detailVisible = false"
    >
      <template #title>
        <div class="detail-modal-title">
          <span>操作详情</span>
          <Tag
            v-if="detailData.responseCode"
            :color="detailData.responseCode === 200 ? 'success' : 'error'"
          >
            {{ detailData.responseCode === 200 ? '成功' : '失败' }}
          </Tag>
        </div>
      </template>

      <div v-if="detailData.id" class="detail-body" :style="{ maxHeight: detailBodyMaxHeight + 'px' }">
        <!-- 头部信息：两列布局，响应/UserAgent 一并收编 -->
        <Descriptions :column="2" size="small" bordered layout="horizontal">
          <DescriptionsItem label="操作时间">{{ detailData.operateTime }}</DescriptionsItem>
          <DescriptionsItem label="操作人">{{ detailData.operatorName || '-' }}</DescriptionsItem>
          <DescriptionsItem label="操作">
            <Space :size="4">
              <Tag>{{ moduleText(detailData.module) }}</Tag>
              <Tag :color="typeTagColor(detailData.operateType)">{{ typeText(detailData.operateType, detailData.targetType) }}</Tag>
            </Space>
          </DescriptionsItem>
          <DescriptionsItem label="对象">
            <span v-if="detailData.targetName">{{ detailData.targetName }}</span>
            <span v-else class="detail-muted">-</span>
            <Tag v-if="detailData.targetType" style="margin-left: 8px">
              {{ targetTypeText(detailData.targetType) }}<span v-if="!isMemberType(detailData.targetType)">#{{ detailData.targetId || '-' }}</span>
            </Tag>
          </DescriptionsItem>
          <DescriptionsItem label="耗时">{{ detailData.durationMs ? detailData.durationMs + 'ms' : '-' }}</DescriptionsItem>
          <DescriptionsItem label="IP">
            <span style="font-family: monospace">{{ detailData.ip || '-' }}</span>
          </DescriptionsItem>
          <DescriptionsItem v-if="detailData.responseCode || detailData.responseMsg" label="响应">
            <Space :size="4">
              <Tag :color="detailData.responseCode === 200 ? 'success' : 'error'">{{ detailData.responseCode }}</Tag>
              <span v-if="detailData.responseMsg">{{ detailData.responseMsg }}</span>
            </Space>
          </DescriptionsItem>
          <DescriptionsItem v-if="detailData.userAgent" label="User Agent">
            <span class="detail-ua">{{ detailData.userAgent }}</span>
          </DescriptionsItem>
        </Descriptions>

        <Divider style="margin: 16px 0"/>

        <!-- 创建内容 / 删除前数据 -->
        <div v-if="isFieldList(detailData.description)" class="detail-section">
          <div class="detail-section-title">
            <AddOutline v-if="detailData.operateType === 'CREATE'" class="section-icon"/>
            <TrashOutline v-else-if="detailData.operateType === 'DELETE'" class="section-icon"/>
            <DocumentOutline v-else class="section-icon"/>
            <span>{{ detailData.operateType === 'DELETE' ? '删除前数据' : '创建内容' }}</span>
          </div>
          <template v-for="group in groupedFieldList" :key="group.name">
            <Divider title-placement="left" class="log-divider">
              <span class="log-group-title">{{ group.name }}</span>
            </Divider>
            <Descriptions :column="1" size="small" bordered>
              <DescriptionsItem v-for="item in group.items" :key="item.field" :label="item.label || item.field">
                <!-- 测试步骤 -->
                <div v-if="item.field === 'testSteps'" class="steps-preview">
                  <div v-for="(step, idx) in parseSteps(item.value)" :key="idx" class="step-card">
                    <div class="step-card-header">步骤 {{ idx + 1 }}</div>
                    <div class="step-card-body">
                      <div class="step-row">
                        <span class="step-row-label">步骤描述</span>
                        <div class="step-row-content" v-html="sanitizeHtml(step.step)"></div>
                      </div>
                      <div class="step-row">
                        <span class="step-row-label">预期结果</span>
                        <div class="step-row-content" v-html="sanitizeHtml(step.expected)"></div>
                      </div>
                    </div>
                  </div>
                </div>
                <!-- 富文本 -->
                <div v-else-if="isRichTextField(item.field)" v-html="sanitizeHtml(item.value)" class="rich-text-preview"></div>
                <!-- 普通字段 -->
                <span v-else-if="item.displayValue">{{ item.displayValue }}</span>
                <span v-else-if="item.value !== undefined && item.value !== null && item.value !== ''">{{ formatFieldValue(item.field, item.value) }}</span>
                <span v-else class="field-empty">（空）</span>
              </DescriptionsItem>
            </Descriptions>
          </template>
        </div>

        <!-- 字段变更对比：三列（字段/修改前/修改后） -->
        <div v-else-if="hasFieldChanges(detailData.description)" class="detail-section">
          <div class="detail-section-title">
            <SwapHorizontalOutline class="section-icon"/>
            <span>字段变更</span>
          </div>
          <template v-for="group in groupedChanges" :key="group.name">
            <Divider title-placement="left" class="log-divider">
              <span class="log-group-title">{{ group.name }}</span>
            </Divider>
            <Table
              class="compare-table"
              size="small"
              bordered
              :columns="compareColumns"
              :data-source="group.items"
              :pagination="false"
              :row-key="(record: any) => record.field"
            >
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'field'">
                  {{ record.label || record.field }}
                </template>
                <template v-else-if="column.key === 'old'">
                  <div v-if="record.field === 'testSteps'" class="steps-preview">
                    <div v-for="(step, idx) in parseSteps(record.old)" :key="idx" class="step-card">
                      <div class="step-card-header">步骤 {{ idx + 1 }}</div>
                      <div class="step-card-body">
                        <div class="step-row">
                          <span class="step-row-label">步骤描述</span>
                          <div class="step-row-content" v-html="sanitizeHtml(step.step)"></div>
                        </div>
                        <div class="step-row">
                          <span class="step-row-label">预期结果</span>
                          <div class="step-row-content" v-html="sanitizeHtml(step.expected)"></div>
                        </div>
                      </div>
                    </div>
                  </div>
                  <div v-else-if="isRichTextField(record.field)" v-html="sanitizeHtml(record.old)" class="rich-text-preview compare-old-text"></div>
                  <span v-else-if="record.oldDisplayValue" class="compare-old-text">{{ record.oldDisplayValue }}</span>
                  <span v-else-if="record.old !== undefined && record.old !== null && record.old !== ''" class="compare-old-text">{{ formatFieldValue(record.field, record.old) }}</span>
                  <span v-else class="field-empty">（空）</span>
                </template>
                <template v-else>
                  <div v-if="record.field === 'testSteps'" class="steps-preview">
                    <div v-for="(step, idx) in parseSteps(record.ne)" :key="idx" class="step-card">
                      <div class="step-card-header">步骤 {{ idx + 1 }}</div>
                      <div class="step-card-body">
                        <div class="step-row">
                          <span class="step-row-label">步骤描述</span>
                          <div class="step-row-content" v-html="sanitizeHtml(step.step)"></div>
                        </div>
                        <div class="step-row">
                          <span class="step-row-label">预期结果</span>
                          <div class="step-row-content" v-html="sanitizeHtml(step.expected)"></div>
                        </div>
                      </div>
                    </div>
                  </div>
                  <div v-else-if="isRichTextField(record.field)" v-html="sanitizeHtml(record.ne)" class="rich-text-preview compare-new-text"></div>
                  <span v-else-if="record.neDisplayValue" class="compare-new-text">{{ record.neDisplayValue }}</span>
                  <span v-else-if="record.ne !== undefined && record.ne !== null && record.ne !== ''" class="compare-new-text">{{ formatFieldValue(record.field, record.ne) }}</span>
                  <span v-else class="field-empty">（空）</span>
                </template>
              </template>
            </Table>
          </template>
        </div>

        <!-- 纯文本描述 -->
        <div v-else-if="detailData.description" class="detail-section">
          <div class="detail-section-title">
            <InformationCircleOutline class="section-icon"/>
            <span>描述</span>
          </div>
          <div class="detail-text-block">{{ detailData.description }}</div>
        </div>

        <!-- 请求参数 -->
        <div v-if="detailData.requestParams" class="detail-section">
          <div class="detail-section-title">
            <CodeSlashOutline class="section-icon"/>
            <span>请求参数</span>
          </div>
          <pre class="code-block">{{ formatJson(detailData.requestParams) }}</pre>
        </div>
      </div>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, reactive, computed, h, defineComponent } from 'vue';
import type { Component } from 'vue';
import type { Dayjs } from 'dayjs';
import {
  App,
  Button,
  Card,
  DateRangePicker,
  Descriptions,
  DescriptionsItem,
  Divider,
  Input,
  Modal,
  Popconfirm,
  Select,
  Space,
  Table,
  Tag,
  Tooltip,
} from 'antdv-next';
import type { TableColumnsType } from 'antdv-next';
import {
  AddOutline,
  BrushOutline,
  CodeSlashOutline,
  DocumentOutline,
  DownloadOutline,
  EyeOutline,
  InformationCircleOutline,
  SearchOutline,
  SwapHorizontalOutline,
  TrashOutline,
} from '@vicons/ionicons5';
import dayjs from 'dayjs';
import {
  getOperationLogList,
  getOperationLogDetail,
  getOperationLogModuleOptions,
  getOperationLogTypeOptions,
  getOperationLogTargetTypeOptions,
  deleteOperationLog,
  batchDeleteOperationLog,
  clearOperationLog,
  exportOperationLog,
} from '@/api/MyApi/operationLog';
import { getUserListByPage } from '@/api/MyApi/user';
import { sanitizeHtml } from '@/utils/sanitize';
import useLoadState from '@/hooks/useLoadState';
import LoadError from '@/components/load-error/index.vue';

const { message } = App.useApp();

const iconVNode = (icon: Component, style: Record<string, string> = {}) =>
  h(icon, { style: { width: '1em', height: '1em', ...style } });

// 变更摘要组件（行内展示用；模板字符串组件与表格 render 共用）
const TECH_FIELDS = ['id','createTime','updateTime','createUserId','updateUserId','createdAt','updatedAt','createUserName','projectId','deleted','isDeleted','deletedAt','serialVersionUID','reqCode','bugCode','caseCode','planCode'];

const ChangeSummary = defineComponent({
  props: {
    description: { type: String, default: '' },
    operateType: { type: String, default: '' },
  },
  setup(props) {
    const parseItems = (desc?: string): any[] => {
      if (!desc) return [];
      try {
        const parsed = JSON.parse(desc);
        return Array.isArray(parsed) ? parsed.filter((c: any) => !TECH_FIELDS.includes(c.field)) : [];
      } catch (e) {
        return [];
      }
    };
    return () => {
      const items = parseItems(props.description);
      const isChange = items.length > 0 && items[0].ne !== undefined;
      const isList = !isChange && items.length > 0 && items[0].value !== undefined;
      const shown = items.slice(0, 3);
      const extra = items.length - shown.length;
      if (isChange || isList) {
        const tagColor = isChange ? 'processing' : props.operateType === 'DELETE' ? 'error' : 'success';
        const prefix = isChange ? '修改了' : props.operateType === 'DELETE' ? '删除前包含' : '包含';
        return h('div', null, [
          h(
            Space,
            { size: 4, wrap: true },
            {
              default: () => [
                h('span', { class: 'ol-summary-hint' }, `${prefix} ${items.length} 个字段`),
                ...shown.map((item) =>
                  h(Tag, { key: item.field, color: tagColor, class: 'ol-summary-tag' }, {
                    default: () => item.label || item.field,
                  })
                ),
                extra > 0 ? h('span', { class: 'ol-summary-hint' }, `+${extra}`) : null,
              ].filter(Boolean),
            }
          ),
        ]);
      }
      if (props.description) {
        return h('span', { class: 'ol-ellipsis', title: props.description }, props.description);
      }
      return h('span', { class: 'ol-muted' }, '-');
    };
  },
});

const { loading, loadError, track } = useLoadState();
const userLoading = ref(false);
const logList = ref<any[]>([]);
const selectedIds = ref<number[]>([]);

// 详情弹窗宽度/内容区高度随视口自适应
const detailModalWidth = ref(960);
const detailBodyMaxHeight = ref(600);
const calcAdaptiveLayout = () => {
  detailModalWidth.value = Math.min(1100, Math.max(680, Math.round(window.innerWidth * 0.6)));
  detailBodyMaxHeight.value = Math.max(320, window.innerHeight - 220);
};
const moduleOptions = ref<any[]>([]);
const typeOptions = ref<any[]>([]);
const targetTypeOptions = ref<any[]>([]);
const userOptions = ref<any[]>([]);
const userIdMap = ref<Record<number, string>>({});

const statusOptions = [
  { label: '成功', value: 'SUCCESS' },
  { label: '失败', value: 'FAIL' },
];

const searchModule = ref<string | null>(null);
const searchType = ref<string | null>(null);
const searchTargetType = ref<string | null>(null);
const searchOperatorId = ref<number | null>(null);
const searchStatus = ref<string | null>(null);
const searchIp = ref('');
const searchKeyword = ref('');
const searchTimeRange = ref<[Dayjs, Dayjs] | null>(null);

const pagination = reactive({
  current: 1,
  pageSize: 20,
  total: 0,
  showSizeChanger: true,
  pageSizeOptions: ['10', '20', '30', '50'],
  showQuickJumper: true,
  showTotal: (total: number) => `共 ${total} 条`,
});

// 详情弹窗
const detailVisible = ref(false);
const detailData = ref<any>({});

const openDetail = async (record: any) => {
  detailData.value = { ...record };
  detailVisible.value = true;
  // 列表不含 requestParams/userAgent 大字段，打开详情时拉取完整数据
  try {
    const res: any = await getOperationLogDetail(record.id);
    if (res.code === 200 && res.data) {
      detailData.value = { ...detailData.value, ...res.data };
    }
  } catch (e) {
    console.error(e);
  }
};

// 模块/操作类型/对象类型的中文文案统一由后端选项接口下发，此处仅做 value→label 查表
const optionLabelMap = (options: any[]) =>
  Object.fromEntries((options || []).map((o: any) => [o.value, o.label]));
const moduleLabelMap = computed(() => optionLabelMap(moduleOptions.value));
const typeLabelMap = computed(() => optionLabelMap(typeOptions.value));
const targetTypeLabelMap = computed(() => optionLabelMap(targetTypeOptions.value));

const moduleText = (module: string) => moduleLabelMap.value[module] || module;

// (操作类型, 对象类型) 组合文案，比单纯类型更具体；未命中回退到后端下发的类型文案
const COMBO_TYPE_MAP: Record<string, string> = {
  'BIND:projectMember': '分配角色',
  'UNBIND:projectMember': '移除成员',
  'CREATE:teamMember': '添加成员',
  'DELETE:teamMember': '移除成员',
  'UPDATE:teamMember': '调整成员',
  'BIND:teamMember': '添加成员',
  'UNBIND:teamMember': '移除成员',
  'BIND:testCase': '绑定自动化',
  'UNBIND:testCase': '解绑自动化',
  'BIND:testPlan': '添加用例',
  'UNBIND:testPlan': '移除用例',
  'EXECUTE:testPlan': '执行计划',
};

const typeText = (type: string, targetType?: string) => {
  const combo = COMBO_TYPE_MAP[`${type}:${targetType}`];
  if (combo) return combo;
  return typeLabelMap.value[type] || type;
};

const targetTypeText = (type: string) => targetTypeLabelMap.value[type] || type;

// 成员类对象的 targetId 是用户ID，拼 #id 会误导成成员主键，不展示
const isMemberType = (targetType?: string) => ['teamMember', 'projectMember'].includes(targetType || '');

// 操作类型标签色（antd 语义色）
const typeTagColor = (type: string): string => {
  const map: Record<string, string> = {
    CREATE: 'success',
    UPDATE: 'processing',
    DELETE: 'error',
    EXECUTE: 'warning',
    TRANSITION: 'default',
    LOGIN: 'default',
    LOGOUT: 'default',
    IMPORT: 'processing',
    EXPORT: 'processing',
    BIND: 'processing',
    UNBIND: 'processing',
    SORT: 'default',
    BATCH_DELETE: 'error',
  };
  return map[type] || 'default';
};

const hasFieldChanges = (desc: string): boolean => {
  if (!desc) return false;
  try {
    const parsed = JSON.parse(desc);
    return Array.isArray(parsed) && parsed.length > 0 && parsed[0].field !== undefined && parsed[0].ne !== undefined;
  } catch (e) {
    return false;
  }
};

// CREATE/DELETE 共用：字段列表格式 [{field, label, value}]
const isFieldList = (desc: string): boolean => {
  if (!desc) return false;
  try {
    const parsed = JSON.parse(desc);
    return Array.isArray(parsed) && parsed.length > 0 && parsed[0].field !== undefined && parsed[0].value !== undefined;
  } catch (e) {
    return false;
  }
};

const parseChanges = (desc: string): any[] => {
  try {
    return JSON.parse(desc);
  } catch (e) {
    return [];
  }
};

const parseFieldList = (desc: string): any[] => {
  try {
    return JSON.parse(desc);
  } catch (e) {
    return [];
  }
};

const formatJson = (json: string): string => {
  try {
    return JSON.stringify(JSON.parse(json), null, 2);
  } catch (e) {
    return json;
  }
};

const loadOptions = async () => {
  try {
    const [modRes, typeRes, targetRes]: any = await Promise.all([
      getOperationLogModuleOptions(),
      getOperationLogTypeOptions(),
      getOperationLogTargetTypeOptions(),
    ]);
    // label 统一由后端下发（中文），前端不再二次翻译
    if (modRes.code === 200) moduleOptions.value = modRes.data || [];
    if (typeRes.code === 200) typeOptions.value = typeRes.data || [];
    if (targetRes.code === 200) targetTypeOptions.value = targetRes.data || [];
  } catch (e) {
    console.error(e);
  }
};

// 操作人远程搜索
const handleSearchUser = async (keyword: string) => {
  userLoading.value = true;
  try {
    const res: any = await getUserListByPage({
      username: keyword || undefined,
      pageNum: 1,
      pageSize: 20,
    });
    if (res.code === 200) {
      const records = res.data?.records || res.data || [];
      userOptions.value = records.map((u: any) => ({
        label: u.nickname || u.username || String(u.id),
        value: u.id,
      }));
    }
  } catch (e) {
    console.error(e);
  } finally {
    userLoading.value = false;
  }
};

const handleUserDropdownOpen = async (visible: boolean) => {
  if (visible && userOptions.value.length === 0) {
    await handleSearchUser('');
  }
};

// 加载用户映射（用于ID转名称）
const loadAllUsers = async () => {
  try {
    const res: any = await getUserListByPage({ pageNum: 1, pageSize: 100 });
    if (res.code === 200) {
      const records = res.data?.records || res.data || [];
      const map: Record<number, string> = {};
      records.forEach((u: any) => {
        map[u.id] = u.nickname || u.username || String(u.id);
      });
      userIdMap.value = map;
    }
  } catch (e) {
    console.error(e);
  }
};

// 格式化字段值：枚举翻译、ID转名称
const formatFieldValue = (field: string, value: any): string => {
  if (value === null || value === undefined || value === '') return '（空）';
  const strValue = String(value);

  // 用户ID映射
  if (['ownerId', 'reporterId', 'assigneeId', 'createUserId', 'updateUserId', 'executeUserId'].includes(field)) {
    const name = userIdMap.value[value];
    return name ? `${name} (${value})` : `用户(${value})`;
  }

  // 状态映射（需求/BUG/用例通用）
  if (field === 'status') {
    const map: Record<string, string> = {
      DRAFT: '草稿', REVIEWING: '评审中', CONFIRMED: '已确认', DEVELOPING: '开发中',
      TESTING: '测试中', RELEASED: '已上线', CLOSED: '已关闭', NEW: '新建',
      FIXING: '修复中', FIXED: '已修复', VERIFIED: '已验证', REJECTED: '已驳回',
      REVIEWED: '已评审', DEPRECATED: '已废弃', ACTIVE: '活跃', INACTIVE: '非活跃',
    };
    return map[strValue] || strValue;
  }

  // 严重程度
  if (field === 'severity') {
    const map: Record<string, string> = { FATAL: '致命', SERIOUS: '严重', NORMAL: '一般', TIPS: '提示' };
    return map[strValue] || strValue;
  }

  // BUG优先级
  if (field === 'priority') {
    const map: Record<string, string> = { URGENT: '紧急', HIGH: '高', MEDIUM: '中', LOW: '低' };
    return map[strValue] || strValue;
  }

  // 用例类型
  if (field === 'caseType') {
    const map: Record<string, string> = { FUNCTION: '功能', API: '接口', PERFORMANCE: '性能', COMPATIBILITY: '兼容', SMOKE: '冒烟' };
    return map[strValue] || strValue;
  }

  // 环境
  if (field === 'environment') {
    const map: Record<string, string> = { TEST: '测试', STAGING: '预发', PROD: '生产' };
    return map[strValue] || strValue;
  }

  // 重现概率
  if (field === 'reproduceRate') {
    const map: Record<string, string> = { ALWAYS: '必现', OFTEN: '经常', SOMETIMES: '偶尔', RARE: '很难复现' };
    return map[strValue] || strValue;
  }

  // 关闭原因
  if (field === 'closeReason') {
    const map: Record<string, string> = { FIXED: '已修复', DUPLICATE: '重复', NOT_BUG: '非BUG', CANNOT_REPRODUCE: '无法复现', WONT_FIX: '暂不修复' };
    return map[strValue] || strValue;
  }

  // 需求类型
  if (field === 'reqType') {
    const map: Record<string, string> = { FEATURE: '功能', BUGFIX: '修复', OPTIMIZE: '优化', TECH_DEBT: '技术债' };
    return map[strValue] || strValue;
  }

  // 来源
  if (field === 'source') {
    const map: Record<string, string> = { CLIENT: '客户', INTERNAL: '内部', COMPETITOR: '竞品', ONLINE: '线上' };
    return map[strValue] || strValue;
  }

  // 参与人（JSON数组：[1,2,3]）
  if (field === 'participants') {
    try {
      const ids = JSON.parse(strValue);
      if (Array.isArray(ids)) {
        const names = ids.map((id: number) => userIdMap.value[id] || `用户(${id})`);
        return names.join(', ');
      }
    } catch (e) {
      return strValue;
    }
  }

  // 特殊ID处理
  if (field === 'parentId' && (value === 0 || value === '0')) return '无';
  if (field === 'moduleId') return `模块(${value})`;
  if (field === 'requirementId') return `需求(${value})`;
  if (field === 'testCaseId') return `用例(${value})`;
  if (field === 'projectId') return `项目(${value})`;
  if (field === 'folderId') return `文件夹(${value})`;
  if (field === 'planCaseId') return `计划用例(${value})`;

  return strValue;
};

// 富文本字段
const RICH_TEXT_FIELDS = ['description', 'reproduceSteps', 'preCondition'];
const isRichTextField = (field: string): boolean => RICH_TEXT_FIELDS.includes(field);

// 解析测试步骤 JSON [{step, expected}, ...]
const parseSteps = (value: any): Array<{ step: string; expected: string }> => {
  if (!value) return [];
  try {
    const parsed = typeof value === 'string' ? JSON.parse(value) : value;
    if (Array.isArray(parsed)) return parsed;
  } catch (e) {
    // 非 JSON 格式（历史数据），返回空数组
  }
  return [];
};

// 技术字段黑名单（弹窗里不展示、自动生成的编码/审计字段）
const TECHNICAL_FIELDS = new Set(TECH_FIELDS);

const isTechnicalField = (field: string): boolean => {
  return TECHNICAL_FIELDS.has(field);
};

// 字段分组定义（与编辑弹窗分组保持一致）
const FIELD_GROUPS: Record<string, Record<string, string[]>> = {
  requirement: {
    基本信息: ['title', 'description'],
    扩展信息: ['moduleId', 'parentId', 'reqType', 'source', 'priority', 'expectReleaseTime'],
    状态管理: ['status', 'version'],
    协作信息: ['ownerId', 'participants', 'tags'],
  },
  bug: {
    基本信息: ['title', 'description', 'reproduceSteps'],
    扩展信息: ['moduleId', 'environment', 'deadline', 'severity', 'priority'],
    状态管理: ['status', 'foundVersion', 'fixedVersion', 'reproduceRate', 'closeReason'],
    协作信息: ['assigneeId', 'requirementId', 'testCaseId', 'tags'],
  },
  testCase: {
    基本信息: ['caseName', 'caseType', 'preCondition', 'testSteps'],
    扩展信息: ['moduleId', 'setIds', 'priority'],
    状态管理: ['status', 'lastResult', 'lastExecuteTime'],
    协作信息: ['requirementId', 'tags'],
  },
  testCaseSet: {
    基本信息: ['setName'],
    扩展信息: ['projectId', 'description'],
    状态管理: [],
    协作信息: [],
  },
  testPlan: {
    基本信息: ['planName', 'description'],
    扩展信息: ['projectId', 'startTime', 'endTime'],
    状态管理: ['status'],
    协作信息: ['tags'],
  },
  qaModule: {
    基本信息: ['moduleName'],
    扩展信息: ['parentId', 'projectId', 'sort'],
    状态管理: [],
    协作信息: [],
  },
  project: {
    基本信息: ['projectName', 'description'],
    扩展信息: ['teamId', 'ownerId', 'tagClassify'],
    状态管理: ['status'],
    统计信息: ['coverage', 'apiTotal', 'uiTotal', 'performanceTotal', 'planTotal', 'uiPass'],
  },
  team: {
    基本信息: ['teamName', 'description'],
    扩展信息: [],
    状态管理: ['status'],
    协作信息: [],
  },
  user: {
    基本信息: ['username', 'nickname', 'email', 'phone'],
    扩展信息: [],
    状态管理: ['status'],
    协作信息: [],
  },
};

const groupOrder = ['基本信息', '扩展信息', '状态管理', '协作信息', '统计信息', '其他信息'];

// 获取字段所在分组
const getFieldGroup = (targetType: string, field: string): string => {
  const groups = FIELD_GROUPS[targetType];
  if (!groups) return '其他信息';
  for (const [groupName, fields] of Object.entries(groups)) {
    if (fields.includes(field)) return groupName;
  }
  return '其他信息';
};

const sortGroups = (groupMap: Map<string, any[]>) =>
  Array.from(groupMap.entries())
    .map(([name, items]) => ({ name, items }))
    .sort((a, b) => {
      const idxA = groupOrder.indexOf(a.name);
      const idxB = groupOrder.indexOf(b.name);
      return (idxA === -1 ? 999 : idxA) - (idxB === -1 ? 999 : idxB);
    });

// 字段变更 - 按分组
const groupedChanges = computed(() => {
  if (!detailData.value.description) return [];
  const changes = parseChanges(detailData.value.description).filter(
    (item: any) => !isTechnicalField(item.field)
  );

  const targetType = detailData.value.targetType;
  const groupMap = new Map<string, any[]>();

  changes.forEach((item: any) => {
    const groupName = getFieldGroup(targetType, item.field);
    if (!groupMap.has(groupName)) {
      groupMap.set(groupName, []);
    }
    groupMap.get(groupName)!.push(item);
  });

  return sortGroups(groupMap);
});

// 字段列表（CREATE/DELETE）- 按分组
const groupedFieldList = computed(() => {
  if (!detailData.value.description) return [];
  const list = parseFieldList(detailData.value.description).filter(
    (item: any) => !isTechnicalField(item.field)
  );

  const targetType = detailData.value.targetType;
  const groupMap = new Map<string, any[]>();

  list.forEach((item: any) => {
    const groupName = getFieldGroup(targetType, item.field);
    if (!groupMap.has(groupName)) {
      groupMap.set(groupName, []);
    }
    groupMap.get(groupName)!.push(item);
  });

  return sortGroups(groupMap);
});

const rowKey = (row: any) => row.id;

const rowClassName = (_row: any, index: number) => (index % 2 === 1 ? 'ol-striped-row' : '');

const compareColumns: TableColumnsType<any> = [
  { title: '字段', key: 'field', width: 140 },
  { title: '修改前', key: 'old' },
  { title: '修改后', key: 'new' },
];

const columns: TableColumnsType<any> = [
  { title: '操作时间', dataIndex: 'operateTime', key: 'operateTime', width: 165 },
  { title: '操作人', dataIndex: 'operatorName', key: 'operatorName', width: 110 },
  {
    title: '操作类型',
    key: 'operateType',
    width: 150,
    render(_, row) {
      return h(Space, { size: 4, wrap: false }, {
        default: () => [
          h(Tag, { class: 'ol-tag' }, { default: () => moduleText(row.module) }),
          h(Tag, { class: 'ol-tag', color: typeTagColor(row.operateType) }, { default: () => typeText(row.operateType, row.targetType) }),
        ],
      });
    },
  },
  {
    title: '对象',
    key: 'targetName',
    width: 220,
    render(_, row) {
      const children: any[] = [];
      if (row.targetType) {
        const idText = row.targetId && !isMemberType(row.targetType) ? `#${row.targetId}` : '';
        children.push(h(Tag, { class: 'ol-tag' }, { default: () => `${targetTypeText(row.targetType)}${idText}` }));
      }
      children.push(
        h(Tooltip, { title: row.targetName || undefined }, {
          default: () => h('span', { class: 'ol-ellipsis' }, row.targetName || '-'),
        })
      );
      return h(Space, { size: 4, wrap: false }, { default: () => children });
    },
  },
  {
    title: '变更摘要',
    key: 'description',
    render(_, row) {
      return h(ChangeSummary, { description: row.description, operateType: row.operateType });
    },
  },
  {
    title: '状态',
    key: 'responseCode',
    width: 80,
    align: 'center',
    render(_, row) {
      if (row.responseCode === 200) return h(Tag, { color: 'success' }, { default: () => '成功' });
      if (row.responseCode) return h(Tag, { color: 'error' }, { default: () => '失败' });
      return h('span', { class: 'ol-muted' }, '-');
    },
  },
  {
    title: '耗时',
    dataIndex: 'durationMs',
    key: 'durationMs',
    width: 90,
    align: 'right',
    render(_, row) {
      if (row.durationMs != null) {
        return h('span', { class: 'ol-muted ol-duration' }, `${row.durationMs}ms`);
      }
      return h('span', { class: 'ol-muted' }, '-');
    },
  },
  {
    title: '操作',
    key: 'operations',
    width: 130,
    fixed: 'right',
    align: 'center',
    render(_, row) {
      return h(Space, { size: 4, wrap: false }, {
        default: () => [
          h(Tooltip, { title: '详情' }, {
            default: () => h(
              Button,
              { size: 'small', type: 'text', onClick: () => openDetail(row) },
              { icon: () => iconVNode(EyeOutline) }
            ),
          }),
          h(
            Popconfirm,
            {
              title: '确定删除该条日志吗？',
              okText: '删除',
              cancelText: '取消',
              onConfirm: () => handleDelete(row),
            },
            {
              default: () => h(Tooltip, { title: '删除' }, {
                default: () => h(
                  Button,
                  { size: 'small', type: 'text', danger: true },
                  { icon: () => iconVNode(TrashOutline) }
                ),
              }),
            }
          ),
        ],
      });
    },
  },
];

const buildParams = () => {
  const params: any = {
    module: searchModule.value ?? undefined,
    operateType: searchType.value ?? undefined,
    targetType: searchTargetType.value ?? undefined,
    operatorId: searchOperatorId.value ?? undefined,
    status: searchStatus.value ?? undefined,
    ip: searchIp.value || undefined,
    keyword: searchKeyword.value || undefined,
  };
  if (searchTimeRange.value) {
    const [start, end] = searchTimeRange.value;
    params.startTime = dayjs(start).format('YYYY-MM-DD HH:mm:ss');
    params.endTime = dayjs(end).format('YYYY-MM-DD HH:mm:ss');
  }
  return params;
};

const loadList = async () => {
  const params: any = {
    ...buildParams(),
    pageNum: pagination.current,
    pageSize: pagination.pageSize,
  };
  const res: any = await track(getOperationLogList(params));
  if (res?.code === 200) {
    logList.value = res.data.list || [];
    pagination.total = res.data.total || 0;
    selectedIds.value = [];
  } else {
    loadError.value = true;
  }
};

const handleSelectionChange = (keys: (string | number)[]) => {
  selectedIds.value = keys.map((k) => Number(k));
};

const handleTableChange = (pagi: any) => {
  pagination.current = pagi.current;
  pagination.pageSize = pagi.pageSize;
  loadList();
};

const handleDelete = async (record: any) => {
  const res: any = await deleteOperationLog(record.id);
  if (res?.code === 200) {
    message.success('删除成功');
    loadList();
  } else {
    message.error(res?.msg || '删除失败');
  }
};

const handleBatchDelete = async () => {
  if (selectedIds.value.length === 0) return;
  const res: any = await batchDeleteOperationLog(selectedIds.value);
  if (res?.code === 200) {
    message.success(`已删除 ${selectedIds.value.length} 条日志`);
    loadList();
  } else {
    message.error(res?.msg || '批量删除失败');
  }
};

const handleClear = async () => {
  const res: any = await clearOperationLog();
  if (res?.code === 200) {
    message.success('已清空操作日志');
    pagination.current = 1;
    loadList();
  } else {
    message.error(res?.msg || '清空失败');
  }
};

const handleExport = async () => {
  try {
    const res: any = await exportOperationLog(buildParams());
    const blobData = res.data || res;
    const blob = blobData instanceof Blob ? blobData : new Blob([blobData], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `operation-log-${Date.now()}.xlsx`;
    a.click();
    URL.revokeObjectURL(url);
  } catch (e) {
    message.error('导出失败');
  }
};

const handleSearch = () => {
  pagination.current = 1;
  loadList();
};

const handleReset = () => {
  searchModule.value = null;
  searchType.value = null;
  searchTargetType.value = null;
  searchOperatorId.value = null;
  searchStatus.value = null;
  searchIp.value = '';
  searchKeyword.value = '';
  searchTimeRange.value = null;
  userOptions.value = [];
  pagination.current = 1;
  loadList();
};

onMounted(() => {
  calcAdaptiveLayout();
  window.addEventListener('resize', calcAdaptiveLayout);
  loadOptions();
  loadAllUsers();
  loadList();
});

onUnmounted(() => {
  window.removeEventListener('resize', calcAdaptiveLayout);
});
</script>

<style lang="less">
/* 表格 render 函数创建的元素不带 scoped 属性，样式挂全局（ol- 前缀防串页） */
.ol-muted {
  color: var(--color-text-3);
}

.ol-duration {
  font-size: 12px;
}

.ol-ellipsis {
  display: inline-block;
  max-width: 110px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: middle;
}

.ol-summary-hint {
  color: var(--color-text-3);
  font-size: 12px;
}

.ol-summary-tag {
  margin-inline-end: 0;
}

.ol-tag {
  margin-inline-end: 0;
}

.ol-striped-row > td {
  background: var(--color-fill-1);
}
</style>

<style scoped>
.operation-log-page {
  width: 100%;
  height: 100%;
  padding: 4px 0 0;
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.log-card {
  border-radius: 12px;
  border: 1px solid var(--ant-color-border-secondary, rgba(15, 23, 42, 0.06));
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.04), 0 8px 24px rgba(15, 23, 42, 0.05);
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.log-card :deep(.ant-card-head) {
  flex-shrink: 0;
  min-height: 48px;
}

.log-card :deep(.ant-card-body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.table-fill {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.filter-bar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px 16px;
  margin-bottom: 16px;
  flex-shrink: 0;
}

.filter-left {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px 16px;
  flex: 1;
  min-width: 0;
}

.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 264px;
}

.filter-field-range {
  width: 544px;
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
.filter-field :deep(.ant-input),
.filter-field :deep(.ant-select),
.filter-field :deep(.ant-picker) {
  flex: 1;
  min-width: 0;
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.btn-icon {
  width: 1em;
  height: 1em;
}

.detail-modal-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 600;
}

.detail-muted {
  color: var(--color-text-3);
}

.detail-ua {
  font-size: 12px;
  color: var(--color-text-3);
  word-break: break-all;
}

/* 详情弹窗内容区：限高内部滚动 */
.detail-body {
  padding: 0 4px;
  overflow-y: auto;
}

.detail-section {
  margin-bottom: 20px;
}

.detail-section-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 10px;
  color: var(--color-primary-6);
}

.section-icon {
  width: 16px;
  height: 16px;
}

.detail-text-block {
  padding: 10px 12px;
  background: var(--color-fill-2);
  border-radius: 4px;
  font-size: 13px;
  line-height: 1.6;
}

.code-block {
  padding: 12px;
  background: #1e1e1e;
  color: #d4d4d4;
  border-radius: 4px;
  font-size: 12px;
  line-height: 1.6;
  overflow-x: auto;
  margin: 0;
  font-family: 'Consolas', 'Monaco', 'Courier New', monospace;
  white-space: pre;
}

/* 分组标题 divider */
.log-divider {
  margin-top: 16px !important;
  margin-bottom: 16px !important;
}

.log-divider:first-child {
  margin-top: 0 !important;
}

/* 分组标题文字 */
.log-group-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--color-primary-6);
}

/* 变更对比表格：长内容顶对齐 */
.compare-table :deep(td) {
  vertical-align: top;
}

/* 空值 */
.field-empty {
  color: var(--color-text-3);
  font-style: italic;
}

/* 修改前/后文字样式 */
.compare-old-text {
  color: #d03050;
  text-decoration: line-through;
}

.compare-new-text {
  color: #18a058;
  font-weight: 500;
}

/* 测试步骤卡片 */
.steps-preview {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.step-card {
  border: 1px solid var(--color-border-2);
  border-radius: 6px;
  overflow: hidden;
  background: var(--color-bg-2);
}

.step-card-header {
  padding: 6px 10px;
  background: var(--color-fill-2);
  font-size: 12px;
  font-weight: 600;
  color: var(--color-text-2);
  border-bottom: 1px solid var(--color-border-2);
}

.step-card-body {
  padding: 8px 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.step-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.step-row-label {
  font-size: 12px;
  color: var(--color-text-3);
  font-weight: 500;
}

.step-row-content {
  font-size: 13px;
  line-height: 1.5;
  word-break: break-all;
  padding: 6px 8px;
  background: var(--color-fill-2);
  border-radius: 4px;
}

.step-row-content :deep(p) {
  margin: 0 0 4px 0;
}

.step-row-content :deep(p:last-child) {
  margin-bottom: 0;
}

/* 富文本预览 */
.rich-text-preview {
  font-size: 13px;
  line-height: 1.6;
  word-break: break-all;
}

.rich-text-preview :deep(p) {
  margin: 0 0 6px 0;
}

.rich-text-preview :deep(p:last-child) {
  margin-bottom: 0;
}

.rich-text-preview :deep(ul),
.rich-text-preview :deep(ol) {
  margin: 4px 0;
  padding-left: 20px;
}

.rich-text-preview :deep(li) {
  margin-bottom: 2px;
}
</style>
