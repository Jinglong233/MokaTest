<template>
  <div class="review-create-page">
    <Breadcrumb :items="['menu.qa', 'menu.qa.testCase', isEdit ? 'menu.qa.reviewEdit' : 'menu.qa.reviewCreate']" />
    <Card class="create-card" variant="borderless" :title="isEdit ? $t('menu.qa.reviewEdit') : $t('menu.qa.reviewCreate')">
      <template #extra>
        <Space>
          <Button @click="handleBack">{{ $t('qa.common.cancel') }}</Button>
          <Button type="primary" :loading="saving" @click="handleSave">{{ $t('qa.common.save') }}</Button>
        </Space>
      </template>

      <Form :model="formData" layout="vertical" class="create-form">
        <Row :gutter="20" class="form-row">
          <!-- 左侧主栏：评审内容 -->
          <Col :xs="24" :lg="16" class="main-col">
            <FormItem :label="$t('qa.review.name')" required>
              <Input v-model:value="formData.title" :placeholder="$t('qa.review.namePlaceholder')" :maxlength="100" show-count />
            </FormItem>

            <FormItem :label="$t('qa.review.description')">
              <TextArea v-model:value="formData.description" :auto-size="{ minRows: 3, maxRows: 6 }" :placeholder="$t('qa.review.descriptionPlaceholder')" />
            </FormItem>

            <!-- 关联用例：仅新建时展示；编辑评审的用例圈选收口到详情页 -->
            <div v-if="!isEdit" class="case-section">
              <div class="case-section-header">
                <span class="case-section-title">{{ $t('qa.review.relatedCases') }}</span>
                <Space>
                  <span v-if="selectedCases.length" class="case-count">{{ $t('qa.review.linkedCount', { count: selectedCases.length }) }}</span>
                  <Button size="small" @click="caseDrawerVisible = true">
                    <template #icon><icon-link /></template>
                    {{ $t('qa.review.linkCases') }}
                  </Button>
                </Space>
              </div>
              <div class="case-table-wrap">
                <Table
                  v-if="selectedCases.length"
                  :data-source="selectedCases"
                  :columns="caseColumns"
                  :pagination="false"
                  row-key="id"
                  size="small"
                  bordered
                  :scroll="{ x: 'max-content' }"
                >
                  <template #bodyCell="{ column, record }">
                    <template v-if="column.key === 'priority'">
                      <Tag :color="priorityColor(record.priority)" size="small">{{ record.priority }}</Tag>
                    </template>
                    <template v-else-if="column.key === 'status'">
                      <Tag :color="caseStatusColor(record.status)" size="small">{{ caseStatusText(record.status) }}</Tag>
                    </template>
                    <template v-else-if="column.key === 'actions'">
                      <Button type="text" size="small" danger @click="removeCase(record)">
                        {{ $t('qa.review.remove') }}
                      </Button>
                    </template>
                  </template>
                </Table>
                <Empty v-else :description="$t('qa.review.noLinkedCases')" style="padding: 24px 0" />
              </div>
            </div>
          </Col>

          <!-- 右侧副栏：属性字段平铺 -->
          <Col :xs="24" :lg="8" class="side-col">
            <FormItem :label="$t('qa.review.module')">
              <TreeSelect
                v-model:value="formData.moduleId"
                :tree-data="reviewModuleTreeData"
                :field-names="{ label: 'moduleName', value: 'id', children: 'children' }"
                :placeholder="$t('qa.review.modulePlaceholder')"
                allow-clear
              />
            </FormItem>

            <!-- 通过规则仅新建时可定，编辑时锁定（改规则会让已投结论的口径失效） -->
            <FormItem v-if="!isEdit" :label="$t('qa.review.passRule')" required>
              <RadioGroup v-model:value="formData.passRule">
                <Radio value="ALL">{{ $t('qa.review.passRuleAll') }}</Radio>
                <Radio value="MAJORITY">{{ $t('qa.review.passRuleMajority') }}</Radio>
              </RadioGroup>
            </FormItem>

            <FormItem :label="$t('qa.review.deadline')">
              <DatePicker v-model:value="formData.deadline" show-time value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%" />
            </FormItem>

            <FormItem :label="$t('qa.review.defaultReviewers')" required :extra="$t('qa.review.defaultReviewersExtra')">
              <Select
                v-model:value="formData.reviewerIds"
                mode="multiple"
                show-search
                :filter-option="false"
                :options="userSelectOptions"
                :placeholder="$t('qa.review.reviewerSearchPlaceholder')"
                :max-tag-count="5"
                @search="handleSearchUser"
                @dropdown-visible-change="handleUserDropdownVisibleChange"
                @popup-scroll="loadMoreUser"
              />
            </FormItem>
          </Col>
        </Row>
      </Form>
    </Card>

    <!-- 用例选择器抽屉 -->
    <CaseSelectDrawer
      v-model:visible="caseDrawerVisible"
      :project-id="projectStore.getProjectId"
      :selected-ids="selectedCaseIds"
      @confirm="handleCaseConfirm"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import {
  App,
  Button,
  Card,
  Col,
  DatePicker,
  Empty,
  Form,
  FormItem,
  Input,
  Radio,
  RadioGroup,
  Row,
  Select,
  Space,
  Table,
  Tag,
  TextArea,
} from 'antdv-next';
import TreeSelect from '@/components/common/SafeTreeSelect.vue';
import { IconLink } from '@/ui/icons';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import { useProjectStore } from '@/store';
import {
  saveTestCaseReview,
  updateTestCaseReview,
  getTestCaseReviewDetail,
  getQaModuleTree,
} from '@/api/MyApi/qa';
import { getUserListByPage } from '@/api/MyApi/user';
import CaseSelectDrawer from './components/CaseSelectDrawer.vue';

const route = useRoute();
const router = useRouter();
const projectStore = useProjectStore();
const { t } = useI18n();
const { message } = App.useApp();

// 编辑模式：路由带 :id 参数则为编辑
const editId = computed(() => route.params.id ? Number(route.params.id) : 0);
const isEdit = computed(() => editId.value > 0);

const formData = ref<any>({
  projectId: projectStore.getProjectId,
  moduleId: undefined,
  title: '',
  description: '',
  passRule: 'ALL',
  deadline: undefined,
  caseIds: [],
  reviewerIds: [],
});

const saving = ref(false);
const reviewModuleTreeData = ref<any[]>([]);

// 已选用例
const selectedCases = ref<any[]>([]);
const selectedCaseIds = computed(() => selectedCases.value.map((c: any) => c.id));
const caseDrawerVisible = ref(false);

// 用户远程搜索 + 滚动加载
const userOptions = ref<any[]>([]);
const userPage = ref({ current: 1, pageSize: 20, keyword: '', hasMore: false, loading: false });
const userSelectOptions = computed(() => userOptions.value.map((u: any) => ({
  label: u.nickname || u.username,
  value: u.id,
})));

const caseColumns = computed(() => [
  { title: t('qa.testCase.code'), dataIndex: 'caseCode', key: 'caseCode', width: 140 },
  { title: t('qa.testCase.name'), dataIndex: 'caseName', key: 'caseName', width: 260, ellipsis: true },
  { title: t('qa.testCase.priority'), key: 'priority', width: 80, align: 'center' as const },
  { title: t('qa.testCase.status'), key: 'status', width: 90, align: 'center' as const },
  { title: t('qa.common.operation'), key: 'actions', width: 70, align: 'center' as const },
]);

const loadReviewModuleTree = async () => {
  const pid = projectStore.getProjectId;
  if (!pid) return;
  try {
    const res: any = await getQaModuleTree(pid, 'REVIEW');
    reviewModuleTreeData.value = res.data || [];
  } catch (e) {
    console.error(e);
  }
};

const handleCaseConfirm = (cases: any[]) => {
  // 合并：保留已有的 + 新增的，去重
  const existingIds = new Set(selectedCases.value.map((c: any) => c.id));
  const newCases = cases.filter((c: any) => !existingIds.has(c.id));
  selectedCases.value = [...selectedCases.value, ...newCases];
};

const removeCase = (record: any) => {
  selectedCases.value = selectedCases.value.filter((c: any) => c.id !== record.id);
};

// 用户搜索
const loadUserOptions = async (keyword?: string, isLoadMore = false) => {
  if (!isLoadMore) {
    userPage.value.current = 1;
    userPage.value.keyword = keyword || '';
    userOptions.value = [];
  }
  try {
    const res: any = await getUserListByPage({
      projectId: projectStore.getProjectId ?? undefined,
      username: userPage.value.keyword || undefined,
      pageNum: userPage.value.current,
      pageSize: userPage.value.pageSize,
    });
    const records = res.data?.records || res.data || [];
    if (isLoadMore) {
      userOptions.value.push(...records);
    } else {
      userOptions.value = records;
    }
    userPage.value.hasMore = records.length >= userPage.value.pageSize;
  } catch (e) {
    console.error(e);
  }
};

const handleSearchUser = (keyword?: string) => loadUserOptions(keyword);
const handleUserDropdownVisibleChange = (visible: boolean) => {
  if (visible) loadUserOptions('');
};
const loadMoreUser = async () => {
  if (!userPage.value.hasMore || userPage.value.loading) return;
  userPage.value.loading = true;
  try {
    userPage.value.current++;
    await loadUserOptions(undefined, true);
  } finally {
    userPage.value.loading = false;
  }
};

const handleSave = async () => {
  if (!formData.value.title || formData.value.title.trim() === '') {
    message.warning(t('qa.review.nameRequired'));
    return;
  }
  if (!formData.value.reviewerIds || formData.value.reviewerIds.length === 0) {
    message.warning(t('qa.review.reviewersRequired'));
    return;
  }
  saving.value = true;
  try {
    formData.value.caseIds = selectedCaseIds.value;
    const res: any = isEdit.value
      ? await updateTestCaseReview(editId.value, formData.value)
      : await saveTestCaseReview(formData.value);
    if (res.code === 200) {
      message.success(isEdit.value ? t('qa.review.updateSuccess') : t('qa.review.createSuccess'));
      if (isEdit.value) {
        router.push({ name: 'qaReviewDetail', params: { id: editId.value } });
      } else {
        router.push({ name: 'qaReview' });
      }
    } else {
      message.error(res.msg || (isEdit.value ? t('qa.review.updateFailed') : t('qa.review.createFailed')));
    }
  } catch (e) {
    console.error(e);
  } finally {
    saving.value = false;
  }
};

const handleBack = () => {
  router.push({ name: 'TestCase', query: { tab: 'review' } });
};

const loadDetail = async () => {
  if (!editId.value) return;
  try {
    const res: any = await getTestCaseReviewDetail(editId.value);
    if (res.code === 200 && res.data) {
      const d = res.data;
      formData.value = {
        projectId: d.projectId,
        moduleId: d.moduleId,
        title: d.title || '',
        description: d.description || '',
        passRule: d.passRule || 'ALL',
        deadline: d.deadline,
        caseIds: [],
        reviewerIds: [],
      };
      // 填充已选用例
      if (d.cases) {
        selectedCases.value = d.cases.map((c: any) => ({
          id: c.testCaseId,
          caseCode: c.caseCode,
          caseName: c.caseName,
          priority: c.priority,
          status: c.caseStatus,
        }));
      }
      // 填充评审人，同时补入 userOptions 以保证下拉可回显
      if (d.reviewers) {
        formData.value.reviewerIds = d.reviewers.map((r: any) => r.reviewerId);
        const existing = new Set(userOptions.value.map((u: any) => u.id));
        for (const r of d.reviewers) {
          if (!existing.has(r.reviewerId)) {
            userOptions.value.push({ id: r.reviewerId, nickname: r.reviewerName, username: r.reviewerName });
          }
        }
      }
    }
  } catch (e) {
    console.error(e);
  }
};

const priorityColor = (p: string) => ({ P0: 'red', P1: 'orange', P2: 'blue' } as Record<string, string>)[p] || 'default';
const caseStatusColor = (s: string) => ({ DRAFT: 'default', REVIEWING: 'gold', REVIEWED: 'green', DEPRECATED: 'red' } as Record<string, string>)[s] || 'default';
const caseStatusText = (s: string) => ({ DRAFT: t('qa.review.caseStatus.draft'), REVIEWING: t('qa.review.status.reviewing'), REVIEWED: t('qa.review.caseStatus.reviewed'), DEPRECATED: t('qa.review.caseStatus.deprecated') } as Record<string, string>)[s] || s;

onMounted(() => {
  loadReviewModuleTree();
  loadUserOptions('');
  if (isEdit.value) loadDetail();
});
</script>

<style scoped lang="less">
.review-create-page {
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
}

.create-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  box-shadow: var(--ant-box-shadow-tertiary);
}

.create-card :deep(.ant-card-body) {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.create-form {
  height: 100%;
}

.form-row {
  height: 100%;
}

.main-col,
.side-col {
  min-width: 0;
}

// 主栏 label 前置竖向蓝条（与用例编辑页保持一致）
.main-col :deep(.ant-form-item-label),
.case-section-title {
  position: relative;
  padding-left: 10px;

  &::before {
    content: '';
    position: absolute;
    left: 0;
    top: 50%;
    transform: translateY(-50%);
    width: 3px;
    height: 14px;
    border-radius: 2px;
    background: rgb(var(--primary-6));
  }
}

.case-section {
  margin-top: 4px;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.case-section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.case-section-title {
  font-weight: 500;
  color: var(--color-text-2);
  display: inline-block;
}

.required-mark {
  color: #f53f3f;
  margin-left: 2px;
}

.case-count {
  color: var(--color-text-2);
  font-size: 13px;
}

.case-table-wrap {
  flex: 1;
  min-height: 0;
  overflow: auto;
}
</style>
