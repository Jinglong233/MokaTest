<template>
  <div class="requirement-form">
    <Form :model="formData" layout="vertical">
      <Row :gutter="20" class="form-row">
        <!-- 左侧主栏：基本信息 -->
        <Col :xs="24" :lg="16" class="main-col">
          <Card class="main-card">
            <FormItem
              name="title"
              :label="$t('qa.requirement.name')"
              :rules="[{ required: true, message: $t('qa.requirement.nameRequired') }]"
              class="title-form-item"
            >
              <Input
                v-model:value="formData.title"
                :placeholder="$t('qa.requirement.nameRequired')"
                size="large"
                class="title-input"
                allow-clear
              />
            </FormItem>

            <FormItem name="description" :label="$t('qa.requirement.description')" class="description-item">
              <RichEditor
                v-model="formData.description"
                :placeholder="$t('qa.requirement.descriptionPlaceholder')"
                height="100%"
                @uploaded="handleUploadedFile"
              />
            </FormItem>
          </Card>
        </Col>

        <!-- 右侧副栏：属性面板 -->
        <Col :xs="24" :lg="8" class="side-col">
          <div class="side-scrollbar">
            <!-- 卡片 A：分类属性 -->
            <Card class="side-card">
              <template #title>
                <div class="card-title">
                  <div class="card-title-dot" style="background: #165dff;" />
                  {{ $t('qa.requirement.section.category') }}
                </div>
              </template>

              <FormItem v-if="fieldVis('moduleId')" name="moduleId" :label="$t('qa.requirement.module')">
                <Select
                  v-model:value="formData.moduleId"
                  :options="moduleSelectOptions"
                  :placeholder="$t('qa.requirement.modulePlaceholder')"
                  allow-clear
                />
              </FormItem>

              <FormItem v-if="fieldVis('parentId')" name="parentId" :label="$t('qa.requirement.parent')">
                <Select
                  v-model:value="formData.parentId"
                  :options="parentSelectOptions"
                  allow-clear
                  show-search
                  :filter-option="false"
                  :placeholder="$t('qa.requirement.parentPlaceholder')"
                  @search="handleSearchParent"
                  @dropdown-visible-change="handleParentDropdownVisibleChange"
                  @popup-scroll="loadMoreParent"
                >
                  <template #popupRender="menu">
                    <div>
                      <VNodeRenderer :vnodes="menu" />
                      <div v-if="parentPage.hasMore" style="padding: 8px; text-align: center; color: #86909c;">
                        {{ $t('qa.requirement.scrollMore') }}
                      </div>
                      <div v-else-if="parentOptions.length > 0" style="padding: 8px; text-align: center; color: #86909c;">
                        {{ $t('qa.requirement.noMore') }}
                      </div>
                    </div>
                  </template>
                </Select>
              </FormItem>

              <Row :gutter="16">
                <Col :span="12">
                  <FormItem v-if="fieldVis('reqType')" name="reqType" :label="$t('qa.requirement.reqType')">
                    <Select v-model:value="formData.reqType" :options="reqTypeOptions" :placeholder="$t('qa.requirement.reqTypePlaceholder')" />
                  </FormItem>
                </Col>
                <Col :span="12">
                  <FormItem v-if="fieldVis('source')" name="source" :label="$t('qa.requirement.source')">
                    <Select v-model:value="formData.source" :options="sourceOptions" :placeholder="$t('qa.requirement.sourcePlaceholder')" />
                  </FormItem>
                </Col>
              </Row>

              <Row :gutter="16">
                <Col :span="12">
                  <FormItem name="priority" :label="$t('qa.requirement.priority')">
                    <Select v-model:value="formData.priority" :options="priorityOptions" :placeholder="$t('qa.requirement.priorityPlaceholder')" />
                  </FormItem>
                </Col>
                <Col :span="12">
                  <FormItem v-if="fieldVis('expectReleaseTime')" name="expectReleaseTime" :label="$t('qa.requirement.expectReleaseTime')">
                    <DatePicker
                      v-model:value="formData.expectReleaseTime"
                      value-format="YYYY-MM-DD"
                      :placeholder="$t('qa.requirement.selectPlaceholder')"
                      style="width: 100%;"
                    />
                  </FormItem>
                </Col>
              </Row>
            </Card>

            <!-- 卡片 B：状态与协作 -->
            <Card class="side-card">
              <template #title>
                <div class="card-title">
                  <div class="card-title-dot" style="background: #00b42a;" />
                  {{ $t('qa.requirement.section.collab') }}
                </div>
              </template>

              <Row :gutter="16">
                <Col :span="12">
                  <FormItem name="status" :label="$t('qa.requirement.currentStatus')">
                    <Select
                      v-model:value="formData.status"
                      :options="allStatuses"
                      :placeholder="$t('qa.requirement.status.draft')"
                      :disabled="!isEdit"
                      class="status-select"
                    />
                  </FormItem>
                </Col>
                <Col :span="12">
                  <FormItem v-if="fieldVis('version')" name="version" :label="$t('qa.requirement.version')">
                    <Input v-model:value="formData.version" :placeholder="$t('qa.requirement.versionPlaceholder')" />
                  </FormItem>
                </Col>
              </Row>

              <FormItem v-if="fieldVis('ownerId')" name="ownerId" :label="$t('qa.requirement.owner')">
                <Select
                  v-model:value="formData.ownerId"
                  :options="userSelectOptions"
                  allow-clear
                  show-search
                  :filter-option="false"
                  :placeholder="$t('qa.requirement.userSearchPlaceholder')"
                  @search="handleSearchUser"
                  @dropdown-visible-change="handleUserDropdownVisibleChange"
                  @popup-scroll="loadMoreUser"
                >
                  <template #popupRender="menu">
                    <div>
                      <VNodeRenderer :vnodes="menu" />
                      <div v-if="userPage.hasMore" style="padding: 8px; text-align: center; color: #86909c;">
                        {{ $t('qa.requirement.scrollMore') }}
                      </div>
                      <div v-else-if="userOptions.length > 0" style="padding: 8px; text-align: center; color: #86909c;">
                        {{ $t('qa.requirement.noMore') }}
                      </div>
                    </div>
                  </template>
                </Select>
              </FormItem>

              <FormItem v-if="fieldVis('participants')" name="participants" :label="$t('qa.requirement.participants')">
                <Select
                  v-model:value="participantIds"
                  mode="multiple"
                  :options="userSelectOptions"
                  allow-clear
                  show-search
                  :filter-option="false"
                  :placeholder="$t('qa.requirement.userSearchPlaceholder')"
                  @search="handleSearchUser"
                  @dropdown-visible-change="handleUserDropdownVisibleChange"
                  @popup-scroll="loadMoreUser"
                >
                  <template #popupRender="menu">
                    <div>
                      <VNodeRenderer :vnodes="menu" />
                      <div v-if="userPage.hasMore" style="padding: 8px; text-align: center; color: #86909c;">
                        {{ $t('qa.requirement.scrollMore') }}
                      </div>
                      <div v-else-if="userOptions.length > 0" style="padding: 8px; text-align: center; color: #86909c;">
                        {{ $t('qa.requirement.noMore') }}
                      </div>
                    </div>
                  </template>
                </Select>
              </FormItem>

              <FormItem v-if="fieldVis('tags')" name="tags" :label="$t('qa.requirement.tags')">
                <Select v-model:value="formData.tags" mode="tags" :placeholder="$t('qa.requirement.tagsPlaceholder')" allow-clear />
              </FormItem>
            </Card>
          </div>
        </Col>
      </Row>
    </Form>
  </div>
</template>

<script setup lang="ts">
import { ref, watch, onMounted, computed, h } from 'vue';
import { useI18n } from 'vue-i18n';
import { App, Card, Col, DatePicker, Form, FormItem, Input, Row, Select } from 'antdv-next';
import RichEditor from '@/components/rich-editor/index.vue';
import {useProjectStore} from '@/store';
import useProjectConfigStore from '@/store/modules/projectConfig';
import {deleteRichTextImages} from '@/api/MyApi/fileUpload';
import {
  getRequirementList,
  getRequirementDetail,
  saveRequirement,
  updateRequirement,
  getQaModuleList,
} from '@/api/MyApi/qa';
import {getUserListByPage} from '@/api/MyApi/user';

const props = defineProps<{
  id?: number | string;
  initialData?: any;
}>();

const emit = defineEmits<{
  (e: 'saved'): void;
}>();

const { message } = App.useApp();
const projectStore = useProjectStore();
const projectConfigStore = useProjectConfigStore();
const { t } = useI18n();
const fieldVis = (key: string) => projectConfigStore.isFieldVisible('requirement', key);



const VNodeRenderer = {
  props: ['vnodes'],
  render(this: { vnodes: any }) {
    return this.vnodes;
  }
};

const formData = ref<any>({});
const participantIds = ref<number[]>([]);
const isEdit = ref(false);
const initialFileIds = ref<Set<string>>(new Set());
const uploadedFileIds = ref<Set<string>>(new Set());
const initialSnapshot = ref('');

const extractFileIds = (html?: string): Set<string> => {
  if (!html) return new Set();
  const regex = /\/api\/file\/download\?fileId=([^"'\s&)]+)/g;
  const result = new Set<string>();
  let match;
  while ((match = regex.exec(html)) !== null) {
    result.add(decodeURIComponent(match[1]));
  }
  return result;
};

const handleUploadedFile = (fileId: string) => {
  uploadedFileIds.value.add(fileId);
};

const buildComparable = () => {
  return {
    ...formData.value,
    participants: participantIds.value,
    tags: Array.isArray(formData.value.tags)
      ? formData.value.tags.slice().sort()
      : formData.value.tags,
  };
};

const isDirty = computed(() => {
  return JSON.stringify(buildComparable()) !== initialSnapshot.value;
});

const updateSnapshot = () => {
  initialSnapshot.value = JSON.stringify(buildComparable());
};

const moduleOptions = ref<any[]>([]);

const parentOptions = ref<any[]>([]);
const parentPage = ref({ current: 1, pageSize: 20, hasMore: true, keyword: '', loading: false });

const userOptions = ref<any[]>([]);
const userPage = ref({ current: 1, pageSize: 20, hasMore: true, keyword: '', loading: false });

const allStatuses = computed(() => [
  { value: 'DRAFT', label: t('qa.requirement.status.draft') },
  { value: 'REVIEWING', label: t('qa.requirement.status.reviewing') },
  { value: 'CONFIRMED', label: t('qa.requirement.status.confirmed') },
  { value: 'DEVELOPING', label: t('qa.requirement.status.developing') },
  { value: 'TESTING', label: t('qa.requirement.status.testing') },
  { value: 'RELEASED', label: t('qa.requirement.status.released') },
  { value: 'CLOSED', label: t('qa.requirement.status.closed') }
]);

const moduleSelectOptions = computed(() =>
  moduleOptions.value.map((m: any) => ({ value: m.id, label: m.moduleName }))
);
const parentSelectOptions = computed(() =>
  parentOptions.value.map((r: any) => ({ value: r.id, label: `${r.reqCode} - ${r.title}` }))
);
const userSelectOptions = computed(() =>
  userOptions.value.map((u: any) => ({ value: u.id, label: u.nickname || u.username }))
);
const reqTypeOptions = computed(() => [
  { value: 'FEATURE', label: t('qa.requirement.type.feature') },
  { value: 'BUGFIX', label: t('qa.requirement.type.bugfix') },
  { value: 'OPTIMIZE', label: t('qa.requirement.type.optimize') },
  { value: 'TECH_DEBT', label: t('qa.requirement.type.techDebt') },
]);
const sourceOptions = computed(() => [
  { value: 'CLIENT', label: t('qa.requirement.source.client') },
  { value: 'INTERNAL', label: t('qa.requirement.source.internal') },
  { value: 'COMPETITOR', label: t('qa.requirement.source.competitor') },
  { value: 'ONLINE', label: t('qa.requirement.source.online') },
]);
const priorityOptions = computed(() =>
  [
    { value: 'P0', color: '#f53f3f' },
    { value: 'P1', color: '#ff7d00' },
    { value: 'P2', color: '#f7ba1e' },
    { value: 'P3', color: '#165dff' },
  ].map((p) => ({
    value: p.value,
    label: h('span', { style: 'display:inline-flex;align-items:center;gap:8px' }, [
      h('span', { style: `display:inline-block;width:8px;height:8px;border-radius:50%;background:${p.color}` }),
      p.value,
    ]),
  }))
);

const loadModuleOptions = async () => {
  if (!projectStore.getProjectId) return;
  try {
    const res: any = await getQaModuleList(projectStore.getProjectId);
    moduleOptions.value = res.data || [];
  } catch (e) {
    console.error(e);
  }
};

const resetForm = () => {
  formData.value = {
    projectId: projectStore.getProjectId,
    priority: 'P2',
    status: 'DRAFT',
    tags: []
  };
  participantIds.value = [];
  parentOptions.value = [];
  userOptions.value = [];
  initialFileIds.value = new Set();
  uploadedFileIds.value = new Set();
  updateSnapshot();
};

const parseParticipants = (record: any) => {
  if (record.participants) {
    try {
      const arr = JSON.parse(record.participants);
      participantIds.value = Array.isArray(arr) ? arr.map(Number) : [];
    } catch {
      participantIds.value = [];
    }
  } else {
    participantIds.value = [];
  }
};

const loadDetail = async (id: number | string) => {
  try {
    const res: any = await getRequirementDetail(Number(id));
    if (res.data) {
      formData.value = {...res.data};
      if (formData.value.tags && typeof formData.value.tags === 'string') {
        formData.value.tags = formData.value.tags.split(',').filter((t: string) => t.trim());
      } else if (!formData.value.tags) {
        formData.value.tags = [];
      }
      parseParticipants(res.data);
      initialFileIds.value = extractFileIds(formData.value.description);
      uploadedFileIds.value = new Set();
      updateSnapshot();
      await handleSearchParent('');
      if (formData.value.parentId && !parentOptions.value.find((r: any) => r.id === formData.value.parentId)) {
        try {
          const parentRes: any = await getRequirementDetail(formData.value.parentId);
          if (parentRes.data) {
            parentOptions.value = [parentRes.data, ...parentOptions.value];
          }
        } catch (e) {
          console.error(e);
        }
      }
      await handleSearchUser('');
      if (formData.value.ownerId && !userOptions.value.find((u: any) => u.id === formData.value.ownerId)) {
        ensureUserInOptions(formData.value.ownerId, formData.value.ownerName);
      }
      if (participantIds.value.length > 0) {
        participantIds.value.forEach((pid: number) => {
          if (!userOptions.value.find((u: any) => u.id === pid)) {
            ensureUserInOptions(pid, '');
          }
        });
      }
    }
  } catch (e) {
    console.error(e);
  }
};

const ensureUserInOptions = (id: number, name?: string) => {
  const exists = userOptions.value.some((u: any) => u.id === id);
  if (exists) return;
  userOptions.value.unshift({id, username: name || '', nickname: name || ''});
};

const handleSearchParent = async (keyword?: string, isLoadMore = false) => {
  if (!projectStore.getProjectId) return;
  if (!isLoadMore) {
    parentPage.value.current = 1;
    parentPage.value.keyword = keyword || '';
    parentOptions.value = [];
  }
  try {
    const res: any = await getRequirementList(
        projectStore.getProjectId,
        parentPage.value.keyword || undefined,
        undefined,
        undefined,
        undefined,
        undefined,
        parentPage.value.current,
        parentPage.value.pageSize
    );
    const records = res.data?.records || [];
    const currentId = formData.value.id;
    const filtered = records.filter((r: any) => r.id !== currentId);
    if (isLoadMore) {
      parentOptions.value.push(...filtered);
    } else {
      parentOptions.value = filtered;
    }
    parentPage.value.hasMore = records.length >= parentPage.value.pageSize;
  } catch (e) {
    console.error(e);
  }
};

const loadMoreParent = async () => {
  if (!parentPage.value.hasMore || parentPage.value.loading) return;
  parentPage.value.loading = true;
  try {
    parentPage.value.current++;
    await handleSearchParent(undefined, true);
  } finally {
    parentPage.value.loading = false;
  }
};

const handleParentDropdownVisibleChange = (visible: boolean) => {
  if (visible) {
    handleSearchParent('');
  }
};

const handleSearchUser = async (keyword?: string, isLoadMore = false) => {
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
      pageSize: userPage.value.pageSize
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

const loadMoreUser = async () => {
  if (!userPage.value.hasMore || userPage.value.loading) return;
  userPage.value.loading = true;
  try {
    userPage.value.current++;
    await handleSearchUser(undefined, true);
  } finally {
    userPage.value.loading = false;
  }
};

const handleUserDropdownVisibleChange = (visible: boolean) => {
  if (visible) {
    handleSearchUser('');
  }
};

const save = async () => {
  if (!formData.value.title) {
    message.warning(t('qa.requirement.nameRequired'));
    return false;
  }
  const payload = {...formData.value};
  if (payload.tags && Array.isArray(payload.tags)) {
    payload.tags = payload.tags.join(',');
  }
  payload.participants = participantIds.value.length > 0 ? JSON.stringify(participantIds.value) : null;
  try {
    const api = isEdit.value ? updateRequirement : saveRequirement;
    const res: any = await api(payload);
    if (res.code === 200) {
      message.success(t('qa.requirement.saveSuccess'));
      // 计算并删除被移除的富文本图片
      const currentFileIds = extractFileIds(formData.value.description);
      const allSessionFileIds = new Set<string>([...initialFileIds.value, ...uploadedFileIds.value]);
      const deletedFileIds = Array.from(allSessionFileIds).filter(id => !currentFileIds.has(id));
      uploadedFileIds.value.clear();
      updateSnapshot();
      if (deletedFileIds.length > 0) {
        deleteRichTextImages(deletedFileIds).catch(() => {
          // 图片删除失败不影响业务保存
        });
      }
      emit('saved');
      return true;
    }
  } catch (e) {
    console.error(e);
  }
  return false;
};

const initForm = async () => {
  if (props.initialData) {
    formData.value = {...props.initialData};
    if (formData.value.tags && typeof formData.value.tags === 'string') {
      formData.value.tags = formData.value.tags.split(',').filter((t: string) => t.trim());
    } else if (!formData.value.tags) {
      formData.value.tags = [];
    }
    parseParticipants(props.initialData);
    isEdit.value = !!props.initialData.id;
    initialFileIds.value = extractFileIds(formData.value.description);
    uploadedFileIds.value = new Set();
    updateSnapshot();
    await handleSearchParent('');
    await handleSearchUser('');
    if (formData.value.parentId && !parentOptions.value.find((r: any) => r.id === formData.value.parentId)) {
      try {
        const parentRes: any = await getRequirementDetail(formData.value.parentId);
        if (parentRes.data) {
          parentOptions.value = [parentRes.data, ...parentOptions.value];
        }
      } catch (e) {
        console.error(e);
      }
    }
    if (formData.value.ownerId && !userOptions.value.find((u: any) => u.id === formData.value.ownerId)) {
      ensureUserInOptions(formData.value.ownerId, formData.value.ownerName);
    }
    if (participantIds.value.length > 0) {
      participantIds.value.forEach((pid: number) => {
        if (!userOptions.value.find((u: any) => u.id === pid)) {
          ensureUserInOptions(pid, '');
        }
      });
    }
  } else if (props.id) {
    isEdit.value = true;
    await loadDetail(props.id);
  } else {
    isEdit.value = false;
    resetForm();
    await handleSearchParent('');
    await handleSearchUser('');
  }
};

defineExpose({
  save,
  isDirty: () => isDirty.value,
});

watch(
    () => projectStore.getProjectId,
    (newId) => {
      if (newId) {
        loadModuleOptions();
      }
    },
    {immediate: true}
);

watch(
    () => [props.id, props.initialData],
    () => {
      initForm();
    },
    {deep: true}
);

onMounted(() => {
  initForm();
});
</script>

<style scoped lang="less">
.requirement-form {
  height: 100%;

  > :deep(.ant-form) {
    height: 100%;
  }
}

.requirement-form :deep(.ant-form-item-label > label) {
  font-weight: 500;
  color: var(--color-text-2);
}

.main-card,
.side-card {
  height: auto;
}

.main-card {
  height: 100%;
  display: flex;
  flex-direction: column;

  :deep(.ant-card-body) {
    flex: 1 1 0;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }
}

.form-row {
  height: 100%;
}

.main-col,
.side-col {
  height: 100%;
}

.description-item {
  margin-bottom: 0;
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  align-items: stretch;

  // 让 form-item 内部各层包装节点全部参与 flex 布局，
  // 使富文本编辑器始终填满剩余空间而不是按视口高度硬算
  :deep(.ant-form-item-label) {
    flex-shrink: 0;
  }

  :deep(.ant-form-item-row),
  :deep(.ant-form-item-control),
  :deep(.ant-form-item-control-input),
  :deep(.ant-form-item-control-input-content) {
    flex: 1 1 0;
    min-height: 0;
    display: flex;
    flex-direction: column;
    align-items: stretch;
  }
}

.title-form-item {
  flex-shrink: 0;
  margin-bottom: 16px;
}

.title-input {
  transition: box-shadow 0.2s ease, border-color 0.2s ease;
}

.title-input :deep(.ant-input) {
  font-size: 18px;
  font-weight: 600;
}

.title-input:focus-within {
  box-shadow: 0 0 0 3px rgba(22, 93, 255, 0.1);
  border-radius: 4px;
}

.side-col {
  margin-top: 20px;
}

.side-scrollbar {
  width: 100%;
}

.side-card + .side-card {
  margin-top: 16px;
}

.card-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--color-text-1);
}

.card-title-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.priority-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-right: 8px;
}

.status-select :deep(.ant-select-selector) {
  background: var(--color-fill-2);
}

// 宽屏双栏（与 Col 的 lg 断点 1200px 对齐）：
// 侧栏滚动容器撑满右列高度，卡片顶对齐，超出栏高时在栏内滚动
@media (min-width: 1200px) {
  .side-col {
    margin-top: 0;
  }

  .side-scrollbar {
    height: 100%;
    overflow-y: auto;
  }
}

// 窄屏单栏堆叠：主栏保持 100% 高度接力（编辑器充满），侧栏自然高度
@media (max-width: 1199px) {
  .side-col {
    height: auto;
  }
}
</style>
