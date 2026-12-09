<template>
  <div class="operation-log-page">
    <Breadcrumb :items="['menu.system', 'menu.system.operationLog']"/>
    <n-card class="general-card" title="操作日志">
      <!-- 筛选栏 -->
      <n-flex justify="space-between" :wrap="true" style="margin-bottom: 16px">
        <n-flex :wrap="true">
          <n-select
            v-model:value="searchModule"
            :options="moduleOptions"
            placeholder="所属模块"
            clearable
            style="width: 140px"
          />
          <n-select
            v-model:value="searchType"
            :options="typeOptions"
            placeholder="操作类型"
            clearable
            style="width: 140px"
          />
          <n-select
            v-model:value="searchTargetType"
            :options="targetTypeOptions"
            placeholder="对象类型"
            clearable
            style="width: 140px"
          />
          <n-select
            v-model:value="searchOperatorId"
            :options="userOptions"
            placeholder="操作人"
            clearable
            filterable
            remote
            :loading="userLoading"
            style="width: 160px"
            @search="handleSearchUser"
            @update:show="handleUserDropdownOpen"
          />
          <n-select
            v-model:value="searchStatus"
            :options="statusOptions"
            placeholder="状态"
            clearable
            style="width: 100px"
          />
          <n-input
            v-model:value="searchIp"
            placeholder="搜索IP"
            clearable
            style="width: 140px"
            @keydown.enter="handleSearch"
          />
          <n-input
            v-model:value="searchKeyword"
            placeholder="搜索描述或对象名称"
            clearable
            style="width: 200px"
            @keydown.enter="handleSearch"
          />
          <n-date-picker
            v-model:value="searchTimeRange"
            type="datetimerange"
            clearable
            style="width: 340px"
          />
          <n-button type="primary" @click="handleSearch">
            <template #icon>
              <n-icon :component="SearchOutline"/>
            </template>
            查询
          </n-button>
          <n-button @click="handleReset">重置</n-button>
        </n-flex>
        <n-flex :wrap="true">
          <n-button
            type="error"
            secondary
            :disabled="selectedIds.length === 0"
            @click="handleBatchDelete"
          >
            <template #icon>
              <n-icon :component="TrashOutline"/>
            </template>
            批量删除
          </n-button>
          <n-popconfirm @positive-click="handleClear">
            <template #trigger>
              <n-button type="error" secondary>
                <template #icon>
                  <n-icon :component="BrushOutline"/>
                </template>
                清空
              </n-button>
            </template>
            确定清空全部操作日志吗？该操作不可恢复！
          </n-popconfirm>
          <n-button @click="handleExport">
            <template #icon>
              <n-icon :component="DownloadOutline"/>
            </template>
            导出
          </n-button>
        </n-flex>
      </n-flex>

      <!-- 表格 -->
      <LoadError v-if="loadError" @retry="loadList"/>
      <n-data-table
        v-else
        v-model:checked-row-keys="selectedIds"
        remote
        striped
        :columns="columns"
        :data="logList"
        :loading="loading"
        :pagination="pagination"
        :row-key="rowKey"
        :max-height="tableHeight"
        :scroll-x="1250"
        @update:page="handlePageChange"
        @update:page-size="handlePageSizeChange"
      />
    </n-card>

    <!-- 详情弹窗：宽度随视口自适应，内容区限高内部滚动 -->
    <n-modal
      v-model:show="detailVisible"
      preset="card"
      :style="{ width: detailModalWidth + 'px' }"
    >
      <template #header>
        <div style="display: flex; align-items: center; gap: 8px">
          <span style="font-size: 16px; font-weight: 600">操作详情</span>
          <n-tag
            v-if="detailData.responseCode"
            :type="detailData.responseCode === 200 ? 'success' : 'error'"
            size="small"
          >
            {{ detailData.responseCode === 200 ? '成功' : '失败' }}
          </n-tag>
        </div>
      </template>

      <div v-if="detailData.id" class="detail-body" :style="{ maxHeight: detailBodyMaxHeight + 'px' }">
        <!-- 头部信息：两列布局，响应/UserAgent 一并收编 -->
        <n-descriptions :column="2" size="small" bordered label-placement="left">
          <n-descriptions-item label="操作时间">{{ detailData.operateTime }}</n-descriptions-item>
          <n-descriptions-item label="操作人">{{ detailData.operatorName || '-' }}</n-descriptions-item>
          <n-descriptions-item label="操作">
            <n-space :size="4">
              <n-tag size="small">{{ moduleText(detailData.module) }}</n-tag>
              <n-tag :type="typeTagType(detailData.operateType)" size="small">{{ typeText(detailData.operateType, detailData.targetType) }}</n-tag>
            </n-space>
          </n-descriptions-item>
          <n-descriptions-item label="对象">
            <span v-if="detailData.targetName">{{ detailData.targetName }}</span>
            <span v-else style="color: #86909c">-</span>
            <n-tag v-if="detailData.targetType" size="tiny" style="margin-left: 8px">
              {{ targetTypeText(detailData.targetType) }}<span v-if="!isMemberType(detailData.targetType)">#{{ detailData.targetId || '-' }}</span>
            </n-tag>
          </n-descriptions-item>
          <n-descriptions-item label="耗时">{{ detailData.durationMs ? detailData.durationMs + 'ms' : '-' }}</n-descriptions-item>
          <n-descriptions-item label="IP">
            <span style="font-family: monospace">{{ detailData.ip || '-' }}</span>
          </n-descriptions-item>
          <n-descriptions-item v-if="detailData.responseCode || detailData.responseMsg" label="响应">
            <n-space :size="4">
              <n-tag :type="detailData.responseCode === 200 ? 'success' : 'error'" size="small">{{ detailData.responseCode }}</n-tag>
              <span v-if="detailData.responseMsg">{{ detailData.responseMsg }}</span>
            </n-space>
          </n-descriptions-item>
          <n-descriptions-item v-if="detailData.userAgent" label="User Agent" :span="2">
            <span style="font-size: 12px; color: #86909c; word-break: break-all">{{ detailData.userAgent }}</span>
          </n-descriptions-item>
        </n-descriptions>

        <n-divider style="margin: 16px 0"/>

        <!-- 创建内容 / 删除前数据 -->
        <div v-if="isFieldList(detailData.description)" class="detail-section">
          <div class="detail-section-title">
            <n-icon v-if="detailData.operateType === 'CREATE'" :component="AddOutline" :size="16"/>
            <n-icon v-else-if="detailData.operateType === 'DELETE'" :component="TrashOutline" :size="16"/>
            <n-icon v-else :component="DocumentOutline" :size="16"/>
            <span>{{ detailData.operateType === 'DELETE' ? '删除前数据' : '创建内容' }}</span>
          </div>
          <template v-for="group in groupedFieldList" :key="group.name">
            <n-divider title-placement="left" class="log-divider">
              <span class="log-group-title">{{ group.name }}</span>
            </n-divider>
            <n-descriptions :column="1" size="small" bordered>
              <n-descriptions-item v-for="item in group.items" :key="item.field" :label="item.label || item.field">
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
              </n-descriptions-item>
            </n-descriptions>
          </template>
        </div>

        <!-- 字段变更对比：n-table 三列（字段/修改前/修改后） -->
        <div v-else-if="hasFieldChanges(detailData.description)" class="detail-section">
          <div class="detail-section-title">
            <n-icon :component="SwapHorizontalOutline" :size="16"/>
            <span>字段变更</span>
          </div>
          <template v-for="group in groupedChanges" :key="group.name">
            <n-divider title-placement="left" class="log-divider">
              <span class="log-group-title">{{ group.name }}</span>
            </n-divider>
            <n-table :bordered="true" size="small" class="compare-table">
              <thead>
                <tr>
                  <th style="width: 140px">字段</th>
                  <th>修改前</th>
                  <th>修改后</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="record in group.items" :key="record.field">
                  <td>{{ record.label || record.field }}</td>
                  <td>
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
                  </td>
                  <td>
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
                  </td>
                </tr>
              </tbody>
            </n-table>
          </template>
        </div>

        <!-- 纯文本描述 -->
        <div v-else-if="detailData.description" class="detail-section">
          <div class="detail-section-title">
            <n-icon :component="InformationCircleOutline" :size="16"/>
            <span>描述</span>
          </div>
          <div class="detail-text-block">{{ detailData.description }}</div>
        </div>

        <!-- 请求参数 -->
        <div v-if="detailData.requestParams" class="detail-section">
          <div class="detail-section-title">
            <n-icon :component="CodeSlashOutline" :size="16"/>
            <span>请求参数</span>
          </div>
          <pre class="code-block">{{ formatJson(detailData.requestParams) }}</pre>
        </div>
      </div>
    </n-modal>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, reactive, computed, h, defineComponent } from 'vue';
import type { VNodeChild } from 'vue';
import { NIcon, NPopconfirm, NSpace, NTag, NTooltip, NButton } from 'naive-ui';
import type { DataTableColumns, PaginationInfo } from 'naive-ui';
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
import { Message } from '@/ui/compat/message';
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

// 变更摘要组件（行内展示用；模板字符串组件与表格 render 共用）
const TECH_FIELDS = ['id','createTime','updateTime','createUserId','updateUserId','createdAt','updatedAt','createUserName','projectId','deleted','isDeleted','deletedAt','serialVersionUID','reqCode','bugCode','caseCode','planCode'];

const ChangeSummary = defineComponent({
  props: ['description', 'operateType'],
  setup(props: any) {
    const parseItems = (desc: string): any[] => {
      if (!desc) return [];
      try {
        const parsed = JSON.parse(desc);
        return Array.isArray(parsed) ? parsed.filter((c: any) => !TECH_FIELDS.includes(c.field)) : [];
      } catch (e) {
        return [];
      }
    };
    const items = parseItems(props.description);
    const isChange = items.length > 0 && items[0].ne !== undefined;
    const isList = !isChange && items.length > 0 && items[0].value !== undefined;
    const shown = items.slice(0, 3);
    const extra = items.length - shown.length;
    return {
      items, shown, extra, isChange, isList,
      description: props.description,
      operateType: props.operateType,
    };
  },
  template: `
    <div v-if="isChange || isList">
      <n-space :size="4" :wrap="true">
        <span style="color: #86909c; font-size: 12px;">
          {{ isChange ? '修改了' : (operateType === 'DELETE' ? '删除前包含' : '包含') }} {{ items.length }} 个字段
        </span>
        <n-tag
          v-for="(item, idx) in shown"
          :key="idx"
          size="tiny"
          :type="isChange ? 'info' : (operateType === 'DELETE' ? 'error' : 'success')"
        >
          {{ item.label || item.field }}
        </n-tag>
        <span v-if="extra > 0" style="color: #86909c; font-size: 12px;">+{{ extra }}</span>
      </n-space>
    </div>
    <span v-else-if="description" class="text-ellipsis" :title="description">{{ description }}</span>
    <span v-else style="color: #86909c;">-</span>
  `,
});

const { loading, loadError, track } = useLoadState();
const userLoading = ref(false);
const logList = ref<any[]>([]);
const selectedIds = ref<number[]>([]);

// 表格体高度随视口自适应（表头固定、表体内滚动）
const tableHeight = ref(500);
// 详情弹窗宽度/内容区高度随视口自适应
const detailModalWidth = ref(960);
const detailBodyMaxHeight = ref(600);
const calcAdaptiveLayout = () => {
  tableHeight.value = Math.max(300, window.innerHeight - 330);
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
const searchTimeRange = ref<[number, number] | null>(null);

const pagination = reactive({
  page: 1,
  pageSize: 20,
  itemCount: 0,
  showSizePicker: true,
  pageSizes: [10, 20, 30, 50],
  showQuickJumper: true,
  prefix: ({ itemCount }: PaginationInfo) => `共 ${itemCount} 条`,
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

// 操作类型标签（naive 原生 type）
type TagType = 'default' | 'primary' | 'info' | 'success' | 'warning' | 'error';
const typeTagType = (type: string): TagType => {
  const map: Record<string, TagType> = {
    CREATE: 'success',
    UPDATE: 'info',
    DELETE: 'error',
    EXECUTE: 'warning',
    TRANSITION: 'default',
    LOGIN: 'default',
    LOGOUT: 'default',
    IMPORT: 'info',
    EXPORT: 'info',
    BIND: 'info',
    UNBIND: 'info',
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
    扩展信息: ['moduleId', 'setIds', 'priority', 'expectDuration'],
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

  return Array.from(groupMap.entries())
    .map(([name, items]) => ({ name, items }))
    .sort((a, b) => {
      const idxA = groupOrder.indexOf(a.name);
      const idxB = groupOrder.indexOf(b.name);
      return (idxA === -1 ? 999 : idxA) - (idxB === -1 ? 999 : idxB);
    });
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

  return Array.from(groupMap.entries())
    .map(([name, items]) => ({ name, items }))
    .sort((a, b) => {
      const idxA = groupOrder.indexOf(a.name);
      const idxB = groupOrder.indexOf(b.name);
      return (idxA === -1 ? 999 : idxA) - (idxB === -1 ? 999 : idxB);
    });
});

const rowKey = (row: any) => row.id;

const columns: DataTableColumns<any> = [
  { title: '操作时间', key: 'operateTime', width: 165 },
  { title: '操作人', key: 'operatorName', width: 110 },
  {
    title: '操作类型',
    key: 'operateType',
    width: 150,
    render(row) {
      return h(NSpace, { size: 4, wrap: false }, {
        default: () => [
          h(NTag, { size: 'small' }, { default: () => moduleText(row.module) }),
          h(NTag, { type: typeTagType(row.operateType), size: 'small' }, { default: () => typeText(row.operateType, row.targetType) }),
        ],
      });
    },
  },
  {
    title: '对象',
    key: 'targetName',
    width: 220,
    render(row) {
      const children: VNodeChild[] = [];
      if (row.targetType) {
        const idText = row.targetId && !isMemberType(row.targetType) ? `#${row.targetId}` : '';
        children.push(h(NTag, { size: 'small' }, { default: () => `${targetTypeText(row.targetType)}${idText}` }));
      }
      children.push(
        h(NTooltip, { placement: 'top-start', disabled: !row.targetName }, {
          trigger: () => h('span', { class: 'text-ellipsis', style: 'max-width: 110px' }, row.targetName || '-'),
          default: () => row.targetName,
        })
      );
      return h(NSpace, { size: 4, wrap: false }, { default: () => children });
    },
  },
  {
    title: '变更摘要',
    key: 'description',
    render(row) {
      return h(ChangeSummary, { description: row.description, operateType: row.operateType });
    },
  },
  {
    title: '状态',
    key: 'responseCode',
    width: 80,
    align: 'center',
    render(row) {
      if (row.responseCode === 200) return h(NTag, { type: 'success', size: 'small' }, { default: () => '成功' });
      if (row.responseCode) return h(NTag, { type: 'error', size: 'small' }, { default: () => '失败' });
      return h('span', { style: 'color: #86909c' }, '-');
    },
  },
  {
    title: '耗时',
    key: 'durationMs',
    width: 90,
    align: 'right',
    render(row) {
      if (row.durationMs != null) {
        return h('span', { style: 'color: #86909c; font-size: 12px' }, `${row.durationMs}ms`);
      }
      return h('span', { style: 'color: #86909c' }, '-');
    },
  },
  {
    title: '操作',
    key: 'operations',
    width: 130,
    fixed: 'right',
    align: 'center',
    render(row) {
      return h(NSpace, { size: 4, wrap: false }, {
        default: () => [
          h(NTooltip, null, {
            trigger: () =>
              h(NButton, { size: 'small', quaternary: true, onClick: () => openDetail(row) },
                { icon: () => h(NIcon, { component: EyeOutline }) }),
            default: () => '详情',
          }),
          h(NPopconfirm, { onPositiveClick: () => handleDelete(row) }, {
            trigger: () =>
              h(NTooltip, null, {
                trigger: () =>
                  h(NButton, { size: 'small', quaternary: true, type: 'error' },
                    { icon: () => h(NIcon, { component: TrashOutline }) }),
                default: () => '删除',
              }),
            default: () => '确定删除该条日志吗？',
          }),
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
  if (searchTimeRange.value && searchTimeRange.value.length === 2) {
    // date-picker 返回时间戳，统一格式化成 MySQL 可识别的字符串
    params.startTime = dayjs(searchTimeRange.value[0]).format('YYYY-MM-DD HH:mm:ss');
    params.endTime = dayjs(searchTimeRange.value[1]).format('YYYY-MM-DD HH:mm:ss');
  }
  return params;
};

const loadList = async () => {
  const params: any = {
    ...buildParams(),
    pageNum: pagination.page,
    pageSize: pagination.pageSize,
  };
  const res: any = await track(getOperationLogList(params));
  if (res?.code === 200) {
    logList.value = res.data.list || [];
    pagination.itemCount = res.data.total || 0;
    selectedIds.value = [];
  } else {
    loadError.value = true;
  }
};

const handleDelete = async (record: any) => {
  const res: any = await deleteOperationLog(record.id);
  if (res?.code === 200) {
    Message.success('删除成功');
    loadList();
  } else {
    Message.error(res?.msg || '删除失败');
  }
};

const handleBatchDelete = async () => {
  if (selectedIds.value.length === 0) return;
  const res: any = await batchDeleteOperationLog(selectedIds.value);
  if (res?.code === 200) {
    Message.success(`已删除 ${selectedIds.value.length} 条日志`);
    loadList();
  } else {
    Message.error(res?.msg || '批量删除失败');
  }
};

const handleClear = async () => {
  const res: any = await clearOperationLog();
  if (res?.code === 200) {
    Message.success('已清空操作日志');
    pagination.page = 1;
    loadList();
  } else {
    Message.error(res?.msg || '清空失败');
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
    Message.error('导出失败');
  }
};

const handleSearch = () => {
  pagination.page = 1;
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
  pagination.page = 1;
  loadList();
};

const handlePageChange = (page: number) => {
  pagination.page = page;
  loadList();
};

const handlePageSizeChange = (pageSize: number) => {
  pagination.pageSize = pageSize;
  pagination.page = 1;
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

<style scoped>
.operation-log-page {
  padding: 16px;
}

.text-ellipsis {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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
  color: rgb(var(--primary-6));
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
  color: rgb(var(--primary-6));
}

/* 变更对比表格：长内容顶对齐 */
.compare-table :deep(td) {
  vertical-align: top;
}

/* 空值 */
.field-empty {
  color: #86909c;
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
  border: 1px solid var(--color-neutral-3);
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
  border-bottom: 1px solid var(--color-neutral-3);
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
  color: #86909c;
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
