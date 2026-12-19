<template>
  <Drawer
    :open="visible"
    size="820px"
    :styles="{ body: { overflow: 'hidden', display: 'flex', flexDirection: 'column' } }"
    class="bug-detail-drawer"
    @close="close"
  >
    <template #title>
      <div class="bdd-header">
        <span class="bdd-code">{{ bugData.bugCode }}</span>
        <Tag :color="bugStatusColor(bugData.status)">{{ bugStatusText(bugData.status) }}</Tag>
        <span class="bdd-title-text">{{ bugData.title }}</span>
      </div>
    </template>

    <Skeleton v-if="loading" active :paragraph="{ rows: 6 }" />

    <Tabs v-else v-model:activeKey="tabKey" class="bdd-tabs" @change="handleTabChange">
      <!-- ========== 基本信息 ========== -->
      <TabPane key="info" :tab="$t('qa.bug.tabInfo')">
        <div class="bdd-info-list">
          <!-- 处理人 -->
          <div class="bdd-field-row">
            <span class="bdd-field-label">{{ $t('qa.bug.handler') }}</span>
            <Select
              v-permission="'qa:bug:update'"
              v-model:value="bugData.assigneeId"
              allow-clear show-search :filter-option="false"
              :placeholder="$t('qa.bug.searchUser')"
              :options="assigneeOptions"
              style="width: 220px;"
              @search="handleSearchUser"
              @dropdown-visible-change="handleUserDropdownVisibleChange"
              @change="(val) => saveOnChange('assigneeId', val)"
            />
          </div>

          <!-- 状态 -->
          <div class="bdd-field-row">
            <span class="bdd-field-label">{{ $t('qa.bug.status') }}</span>
            <Select
              v-permission="'qa:bug:transition'"
              v-model:value="bugData.status"
              :placeholder="$t('qa.bug.statusSelectPlaceholder')"
              :options="allBugStatuses"
              style="width: 220px;"
              @change="(val) => saveOnChange('status', val)"
            />
          </div>

          <!-- 严重程度 -->
          <div class="bdd-field-row">
            <span class="bdd-field-label">{{ $t('qa.bug.severity') }}</span>
            <Select
              v-permission="'qa:bug:update'"
              v-model:value="bugData.severity"
              :placeholder="$t('qa.bug.pleaseSelect')"
              :options="severityOptions"
              style="width: 220px;"
              @change="(val) => saveOnChange('severity', val)"
            />
          </div>

          <!-- 标签 -->
          <div class="bdd-field-row">
            <span class="bdd-field-label">{{ $t('qa.bug.tags') }}</span>
            <Select
              v-permission="'qa:bug:update'"
              v-model:value="bugTags"
              mode="tags"
              :placeholder="$t('qa.bug.tagsPlaceholder')"
              allow-clear
              style="width: 300px;"
              @blur="saveTagsOnChange"
            />
          </div>
        </div>
      </TabPane>

      <!-- ========== 详情 ========== -->
      <TabPane key="detail" :tab="$t('qa.bug.actionDetail')">
        <div class="bdd-detail-toolbar">
          <template v-if="!detailEditing">
            <Button v-permission="'qa:bug:update'" size="small" @click="startDetailEdit">
              <template #icon><IconEdit /></template>{{ $t('qa.bug.actionEdit') }}
            </Button>
          </template>
          <template v-else>
            <span class="bdd-editing-tip">{{ $t('qa.bug.editing') }}</span>
            <Space>
              <Button size="small" @click="cancelDetailEdit">{{ $t('qa.common.cancel') }}</Button>
              <Button type="primary" size="small" :loading="detailSaving" @click="saveDetailEdit">{{ $t('qa.common.save') }}</Button>
            </Space>
          </template>
        </div>
        <div class="bdd-detail">
          <div class="bdd-section">
            <div class="bdd-section-title">{{ $t('qa.bug.description') }}</div>
            <RichEditor v-if="!detailEditing" :model-value="bugData.description" readonly :auto-height="true" />
            <RichEditor v-else v-model="detailForm.description" :auto-height="true" />
          </div>
          <div class="bdd-section">
            <div class="bdd-section-title">{{ $t('qa.bug.reproduce') }}</div>
            <RichEditor v-if="!detailEditing" :model-value="bugData.reproduceSteps" readonly :auto-height="true" />
            <RichEditor v-else v-model="detailForm.reproduceSteps" :auto-height="true" />
          </div>
        </div>
      </TabPane>

      <!-- ========== 用例 ========== -->
      <TabPane key="case">
        <template #tab>{{ $t('qa.testCase.tab.case') }}<span v-if="linkedCaseList.length" class="tab-count">{{ linkedCaseList.length }}</span></template>
        <div class="bdd-case">
          <div class="bdd-case-toolbar">
            <span class="bdd-case-tip">{{ $t('qa.bug.linkedCasesTip') }}</span>
            <Button v-permission="'qa:bug:update'" size="small" @click="openCaseSelectDrawer">
              <template #icon><IconLink /></template>{{ $t('qa.bug.linkCase') }}
            </Button>
          </div>
          <Table
            v-if="linkedCaseList.length"
            :data-source="linkedCaseList"
            :loading="caseLoading"
            :pagination="false"
            size="small"
            row-key="id"
            :columns="linkedCaseColumns"
            :scroll="{ y: 'calc(100vh - 400px)' }"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'actions'">
                <Popconfirm :title="$t('qa.bug.unbindConfirm')" @confirm="handleUnbindCase(record.id)">
                  <Button v-permission="'qa:bug:update'" type="text" size="small" danger>{{ $t('qa.bug.unbind') }}</Button>
                </Popconfirm>
              </template>
            </template>
          </Table>
          <Empty v-else :description="$t('qa.bug.noLinkedCases')" />
        </div>
      </TabPane>

      <!-- ========== 评论 ========== -->
      <TabPane key="comments">
        <template #tab>{{ $t('qa.bug.comments') }}<span v-if="commentTree.length" class="tab-count">{{ commentTree.length }}</span></template>
        <div class="bdd-comments">
          <!-- 评论列表 -->
          <div v-if="commentTree.length" class="bdd-comment-list">
            <div v-for="cmt in commentTree" :key="cmt.id" :id="'bdd-comment-' + cmt.id" class="bdd-comment-item" :class="{ 'bdd-comment-flash': flashCommentId === cmt.id }">
              <Avatar class="bdd-comment-avatar" :size="32" :src="cmt.createUserAvatar || undefined" :style="cmt.createUserAvatar ? {} : { backgroundColor: avatarColor(commentName(cmt)) }">{{ cmt.createUserAvatar ? '' : avatarText(commentName(cmt)) }}</Avatar>
              <div class="bdd-comment-main">
                <div class="bdd-comment-head">
                  <span class="bdd-comment-user">{{ commentName(cmt) }}</span>
                  <span class="bdd-comment-time">{{ cmt.createTime }}</span>
                  <div v-permission="'qa:bug:comment:create'" class="bdd-comment-actions">
                    <TypographyLink @click="startReply(cmt, null)">{{ $t('qa.bug.reply') }}</TypographyLink>
                    <template v-if="cmt.createUserId === currentUserId">
                      <TypographyLink @click="startEditComment(cmt)">{{ $t('qa.bug.actionEdit') }}</TypographyLink>
                      <Popconfirm :title="$t('qa.bug.deleteCommentConfirm')" @confirm="handleDeleteComment(cmt)">
                        <TypographyLink type="danger">{{ $t('qa.common.delete') }}</TypographyLink>
                      </Popconfirm>
                    </template>
                  </div>
                </div>
                <div v-if="editingCommentId === cmt.id" class="bdd-comment-edit-input">
                  <RichEditor v-model="editingContent" auto-height mention :mention-list="mentionOptions" :placeholder="$t('qa.bug.editCommentPlaceholder')" @mention-trigger="handleMentionSearch('')" @mention="onMentionSelect" />
                  <div class="bdd-edit-actions">
                    <Button type="primary" size="small" :loading="commentSaving" @click="saveEditComment(cmt)">{{ $t('qa.common.save') }}</Button>
                    <TypographyLink @click="editingCommentId = null">{{ $t('qa.common.cancel') }}</TypographyLink>
                  </div>
                </div>
                <RichEditor v-else :model-value="cmt.content" readonly />

                <!-- 回复列表 -->
                <template v-if="cmt.replies && cmt.replies.length">
                  <div v-if="expandedReplyIds.has(cmt.id)" class="bdd-reply-list">
                    <div v-for="reply in cmt.replies" :key="reply.id" :id="'bdd-comment-' + reply.id" class="bdd-reply-item" :class="{ 'bdd-comment-flash': flashCommentId === reply.id }">
                      <Avatar class="bdd-comment-avatar" :size="24" :src="reply.createUserAvatar || undefined" :style="reply.createUserAvatar ? {} : { backgroundColor: avatarColor(commentName(reply)) }">{{ reply.createUserAvatar ? '' : avatarText(commentName(reply)) }}</Avatar>
                      <div class="bdd-comment-main">
                        <div class="bdd-comment-head">
                          <span class="bdd-comment-user">{{ $t('qa.bug.replyTo', { from: commentName(reply), to: commentName(cmt) }) }}</span>
                          <div v-permission="'qa:bug:comment:create'" class="bdd-comment-actions">
                            <TypographyLink @click="startReply(cmt, reply)">{{ $t('qa.bug.reply') }}</TypographyLink>
                            <template v-if="reply.createUserId === currentUserId">
                              <TypographyLink @click="startEditComment(reply)">{{ $t('qa.bug.actionEdit') }}</TypographyLink>
                              <Popconfirm :title="$t('qa.bug.deleteReplyConfirm')" @confirm="handleDeleteComment(reply)">
                                <TypographyLink type="danger">{{ $t('qa.common.delete') }}</TypographyLink>
                              </Popconfirm>
                            </template>
                          </div>
                        </div>
                        <div v-if="editingCommentId === reply.id" class="bdd-comment-edit-input">
                          <RichEditor v-model="editingContent" auto-height mention :mention-list="mentionOptions" :placeholder="$t('qa.bug.editCommentPlaceholder')" @mention-trigger="handleMentionSearch('')" @mention="onMentionSelect" />
                          <div class="bdd-edit-actions">
                            <Button type="primary" size="small" :loading="commentSaving" @click="saveEditComment(reply)">{{ $t('qa.common.save') }}</Button>
                            <TypographyLink @click="editingCommentId = null">{{ $t('qa.common.cancel') }}</TypographyLink>
                          </div>
                        </div>
                        <RichEditor v-else :model-value="reply.content" readonly />
                        <span class="bdd-comment-time">{{ reply.createTime }}</span>
                      </div>
                    </div>
                  </div>
                  <div class="bdd-reply-toggle" @click="toggleReplies(cmt.id)">
                    <template v-if="expandedReplyIds.has(cmt.id)">{{ $t('qa.bug.collapseReplies') }} <IconUp /></template>
                    <template v-else>{{ $t('qa.bug.expandReplies', { count: cmt.replies.length }) }} <IconDown /></template>
                  </div>
                </template>

                <!-- 行内回复输入框 -->
                <div v-if="replyParentId === cmt.id" class="bdd-reply-input">
                  <RichEditor v-model="replyContent" auto-height mention :mention-list="mentionOptions" :placeholder="$t('qa.bug.replyPlaceholder', { name: replyTargetName })" @mention-trigger="handleMentionSearch('')" @mention="onMentionSelect" />
                  <div class="bdd-reply-actions">
                    <Button type="primary" size="small" :loading="commentSaving" @click="handleSaveReply(cmt)">{{ $t('qa.bug.reply') }}</Button>
                    <TypographyLink @click="cancelReply">{{ $t('qa.common.cancel') }}</TypographyLink>
                  </div>
                </div>
              </div>
            </div>
          </div>
          <Empty v-else :description="$t('qa.bug.noComments')" />

        </div>
      </TabPane>

      <!-- ========== 变更历史 ========== -->
      <TabPane key="history" :tab="$t('qa.bug.history')">
        <div class="bdd-history">
          <Timeline v-if="historyList.length > 0">
            <TimelineItem v-for="item in historyList" :key="item.id">
              <template #content>
                <div class="bdd-history-head">
                  <span class="bdd-history-time">{{ item.operateTime }}</span>
                </div>
                <div class="bdd-history-content">
                  <span class="bdd-history-field">{{ fieldNameText(item.fieldName) }}</span>:
                  <span class="bdd-history-old">{{ displayValue(item.fieldName, item.oldValue) }}</span>
                  →
                  <span class="bdd-history-new">{{ displayValue(item.fieldName, item.newValue) }}</span>
                </div>
              </template>
            </TimelineItem>
          </Timeline>
          <Empty v-else :description="$t('qa.bug.noHistory')" />
        </div>
      </TabPane>
    </Tabs>

    <!-- 关联用例抽屉（二级） -->
    <Drawer
      :open="caseSelectVisible"
      :size="1000"
      :styles="{ body: { overflow: 'hidden', display: 'flex', flexDirection: 'column' } }"
      @close="caseSelectVisible = false"
    >
      <template #title>{{ $t('qa.bug.linkCase') }}</template>
      <div class="case-select-body">
        <!-- 左侧模块树 -->
        <div class="case-select-side">
          <InputSearch v-model:value="moduleKeyword" :placeholder="$t('qa.bug.searchModule')" style="margin-bottom: 8px;" size="small" />
          <div class="case-select-tree-scroll">
            <Tree
              :tree-data="filteredModuleTree"
              :field-names="{ key: 'id', title: 'moduleName' }"
              :default-expand-all="true"
              :selected-keys="selectedModuleKeys"
              @select="(keys, info) => handleModuleSelect(keys, info.node)"
            >
              <template #titleRender="nodeData">
                <span>{{ nodeData.moduleName }}</span>
              </template>
            </Tree>
          </div>
        </div>
        <!-- 右侧用例列表 -->
        <div class="case-select-main">
          <div class="case-select-toolbar">
            <InputSearch v-model:value="caseKeyword" :placeholder="$t('qa.bug.searchCasePlaceholder')" allow-clear style="width: 240px" @search="searchCases" />
            <span class="selected-count">{{ $t('qa.bug.selectedCount', { count: tempSelectedCaseIds.length }) }}</span>
          </div>
          <Table
            :data-source="caseOptions"
            :loading="caseSearching"
            :pagination="{
              current: casePagination.current,
              pageSize: casePagination.pageSize,
              total: casePagination.total,
              onChange: onCasePageChange,
            }"
            size="small"
            row-key="id"
            :scroll="{ y: 400 }"
            :columns="caseSelectColumns"
            :row-selection="{
              type: 'checkbox',
              selectedRowKeys: tempSelectedCaseIds,
              onChange: onCaseSelectionChange,
            }"
          />
        </div>
      </div>
      <template #footer>
        <Space>
          <Button @click="caseSelectVisible = false">{{ $t('qa.common.cancel') }}</Button>
          <Button type="primary" :loading="caseBinding" @click="handleBindCases">{{ $t('qa.bug.confirmLink') }}</Button>
        </Space>
      </template>
    </Drawer>

    <template #footer>
      <div v-permission="'qa:bug:comment:create'" class="bdd-comment-input-bar">
        <Input v-if="!commentEditorActive" v-model:value="newComment" :placeholder="$t('qa.bug.commentPlaceholder')" allow-clear @focus="commentEditorActive = true" />
        <template v-else>
          <RichEditor v-model="newComment" auto-height mention :mention-list="mentionOptions" :placeholder="$t('qa.bug.commentRichPlaceholder')" @keydown="handleCommentKeydown" @mention-trigger="handleMentionSearch('')" @mention="onMentionSelect" />
          <div class="bdd-comment-input-actions">
            <Button type="primary" size="small" :loading="commentSaving" @click="handleSaveComment">{{ $t('qa.bug.publish') }}</Button>
            <Button size="small" @click="commentEditorActive = false; newComment = ''">{{ $t('qa.common.cancel') }}</Button>
          </div>
        </template>
      </div>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ref, computed, watch, nextTick } from 'vue';
import { useI18n } from 'vue-i18n';
import {
  App,
  Avatar,
  Button,
  Drawer,
  Empty,
  Input,
  InputSearch,
  Popconfirm,
  Select,
  Skeleton,
  Space,
  Table,
  Tabs,
  TabPane,
  Tag,
  Timeline,
  TimelineItem,
  TypographyLink,
} from 'antdv-next';
import { IconLink, IconEdit, IconDown, IconUp } from '@/ui/icons';
import RichEditor from '@/components/rich-editor/index.vue';
import {
  getBugDetail,
  getBugCommentList,
  saveBugComment,
  deleteBugComment,
  getBugOperationLogList,
  bindBugCases,
  unbindBugCase,
  getBugLinkedCases,
  getTestCaseList,
  getQaModuleTree,
  updateBug,
  transitionBugStatus,
} from '@/api/MyApi/qa';
import { getUserListByPage } from '@/api/MyApi/user';
import { useProjectStore, useUserStore } from '@/store';

const props = defineProps<{
  visible: boolean;
  bugId: number | null;
  activeTab?: string;
  highlightCommentId?: number;
}>();

const emit = defineEmits<{
  (e: 'update:visible', val: boolean): void;
  (e: 'refresh'): void;
}>();

const projectStore = useProjectStore();
const userStore = useUserStore();
const { t } = useI18n();
const { message } = App.useApp();
const loading = ref(false);
const tabKey = ref('info');
const bugData = ref<any>({});

// 基本信息 - 始终可编辑，变更即保存
const userOptions = ref<any[]>([]);
const userPage = ref({ current: 1, pageSize: 20, hasMore: true, keyword: '', loading: false });

const allBugStatuses = computed(() => [
  { value: 'NEW', label: t('qa.bug.status.new') },
  { value: 'CONFIRMED', label: t('qa.bug.status.confirmed') },
  { value: 'FIXING', label: t('qa.bug.status.fixing') },
  { value: 'FIXED', label: t('qa.bug.status.fixed') },
  { value: 'VERIFIED', label: t('qa.bug.status.verified') },
  { value: 'CLOSED', label: t('qa.bug.status.closed') },
  { value: 'REJECTED', label: t('qa.bug.status.rejected') },
]);

const severityOptions = computed(() => [
  { value: 'FATAL', label: t('qa.bug.severity.fatal') },
  { value: 'SERIOUS', label: t('qa.bug.severity.serious') },
  { value: 'NORMAL', label: t('qa.bug.severity.normal') },
  { value: 'TIPS', label: t('qa.bug.severity.tips') },
]);

const assigneeOptions = computed(() =>
  userOptions.value.map((u: any) => ({ value: u.id, label: u.nickname || u.username }))
);

const linkedCaseColumns = computed(() => [
  { title: t('qa.testCase.code'), dataIndex: 'caseCode', key: 'caseCode', width: 120 },
  { title: t('qa.testCase.name'), dataIndex: 'caseName', key: 'caseName', ellipsis: true },
  { title: t('qa.testCase.priority'), dataIndex: 'priority', key: 'priority', width: 80 },
  { title: t('qa.common.operation'), key: 'actions', width: 70, align: 'center' as const },
]);

const caseSelectColumns = computed(() => [
  { title: t('qa.testCase.code'), dataIndex: 'caseCode', key: 'caseCode', width: 120 },
  { title: t('qa.testCase.name'), dataIndex: 'caseName', key: 'caseName', ellipsis: true },
  { title: t('qa.testCase.priority'), dataIndex: 'priority', key: 'priority', width: 80 },
]);

// 标签 computed（bugData.tags 是逗号字符串，前端用数组）
const bugTags = computed({
  get: () => parseTags(bugData.value.tags),
  set: (val: string[]) => { bugData.value.tags = val.join(','); },
});

const saveOnChange = async (field: string, val: any) => {
  if (val === undefined || val === null) return;
  try {
    if (field === 'status') {
      const res: any = await transitionBugStatus(bugData.value.id, val);
      if (res.code === 200) { message.success(t('qa.bug.statusUpdated')); emit('refresh'); }
    } else {
      const payload = { ...bugData.value, [field]: val || null };
      const res: any = await updateBug(payload);
      if (res.code === 200) { message.success(t('qa.bug.updateSuccess')); emit('refresh'); }
    }
  } catch (e) {
    console.error(e);
  }
};

const saveTagsOnChange = async () => {
  const tagsStr = bugTags.value.join(',');
  try {
    const payload = { ...bugData.value, tags: tagsStr };
    const res: any = await updateBug(payload);
    if (res.code === 200) { message.success(t('qa.bug.tagsUpdated')); emit('refresh'); }
  } catch (e) {
    console.error(e);
  }
};

// 详情 tab editing
const detailEditing = ref(false);
const detailSaving = ref(false);
const detailForm = ref<any>({});

const startDetailEdit = () => {
  detailForm.value = {
    description: bugData.value.description || '',
    reproduceSteps: bugData.value.reproduceSteps || '',
  };
  detailEditing.value = true;
};

const cancelDetailEdit = () => {
  detailEditing.value = false;
  detailForm.value = {};
};

const saveDetailEdit = async () => {
  detailSaving.value = true;
  try {
    const payload = { ...bugData.value, description: detailForm.value.description, reproduceSteps: detailForm.value.reproduceSteps };
    const res: any = await updateBug(payload);
    if (res.code === 200) {
      message.success(t('qa.bug.saveSuccess'));
      bugData.value.description = detailForm.value.description;
      bugData.value.reproduceSteps = detailForm.value.reproduceSteps;
      detailEditing.value = false;
      emit('refresh');
    }
  } catch (e) {
    console.error(e);
  } finally {
    detailSaving.value = false;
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
      pageSize: userPage.value.pageSize,
    });
    const records = res.data?.records || res.data || [];
    userOptions.value = isLoadMore ? [...userOptions.value, ...records] : records;
    userPage.value.hasMore = records.length >= userPage.value.pageSize;
  } catch (e) {
    console.error(e);
  }
};

const handleUserDropdownVisibleChange = (visible: boolean) => {
  if (visible) handleSearchUser('');
};

// 评论
const commentList = ref<any[]>([]);
const commentTree = computed(() => commentList.value);
const newComment = ref('');
const commentSaving = ref(false);
const commentEditorActive = ref(false);
const editingCommentId = ref<number | null>(null);
const editingContent = ref('');
const replyParentId = ref<number | null>(null);
const replyContent = ref('');
const replyTarget = ref<any>(null);
const replyTargetName = computed(() =>
  replyTarget.value
    ? replyTarget.value.createUserName || t('qa.bug.userFallback', { id: replyTarget.value.createUserId })
    : ''
);
const expandedReplyIds = ref<Set<number>>(new Set());
const flashCommentId = ref<number | null>(null);
const currentUserId = computed(() => userStore.userInfo?.id);

// 提及下拉选项 + 昵称→用户ID映射
const mentionOptions = ref<{ label: string; value: string }[]>([]);
const mentionNameIdMap = ref<Record<string, number>>({});

const commentName = (cmt: any) => cmt.createUserName || t('qa.bug.userFallback', { id: cmt.createUserId });

// Ctrl+Enter 发表（Enter 留给换行和提及下拉的选项确认）
const handleCommentKeydown = (e: KeyboardEvent) => {
  if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') { e.preventDefault(); handleSaveComment(); }
};

// 输入 @ 后按关键词拉取项目成员
const handleMentionSearch = async (text: string) => {
  try {
    const res: any = await getUserListByPage({
      projectId: projectStore.getProjectId ?? undefined,
      username: text || undefined,
      pageNum: 1,
      pageSize: 20,
    });
    const users = res.data?.records || res.data || [];
    users.forEach((u: any) => {
      const name = u.nickname || u.username;
      if (name && u.id != null) mentionNameIdMap.value[name] = u.id;
    });
    mentionOptions.value = users
      .map((u: any) => ({ label: u.nickname || u.username, value: u.nickname || u.username }))
      .filter((o: any) => o.value);
  } catch (e) { console.error(e); }
};

// 富文本空内容检测（wangEditor 空内容返回 <p><br></p>）
const isEmptyRichContent = (html: string) => {
  if (!html || !html.trim()) return true;
  const text = html.replace(/<[^>]+>/g, '').replace(/&nbsp;/g, ' ').trim();
  return !text;
};

// 提交时从评论文本解析 @昵称 → 用户ID（后端据此发站内信）
const extractMentionIds = (content: string): number[] => {
  const ids: number[] = [];
  Object.entries(mentionNameIdMap.value).forEach(([name, id]) => {
    if (content.includes(`@${name}`) && !ids.includes(id)) ids.push(id);
  });
  return ids;
};

// @提及下拉选中回调（mentionNameIdMap 在 handleMentionSearch 时已填充）
const onMentionSelect = (_value: string) => {};

const startReply = (cmt: any, reply: any | null) => {
  replyParentId.value = cmt.id;
  replyTarget.value = reply || cmt;
  replyContent.value = reply ? `<p>@${replyTargetName.value} </p>` : '';
  const targetUserId = replyTarget.value?.createUserId;
  if (targetUserId && replyTargetName.value) {
    mentionNameIdMap.value[replyTargetName.value] = targetUserId;
  }
};

const cancelReply = () => {
  replyParentId.value = null;
  replyTarget.value = null;
  replyContent.value = '';
};

const handleSaveReply = async (cmt: any) => {
  if (isEmptyRichContent(replyContent.value)) {
    message.warning(t('qa.bug.replyEmpty'));
    return;
  }
  commentSaving.value = true;
  try {
    const content = replyContent.value.trim();
    const mentionIds = extractMentionIds(content);
    const res: any = await saveBugComment({
      bugId: bugData.value.id,
      parentId: cmt.id,
      content,
      mentionUserIds: mentionIds.length ? JSON.stringify(mentionIds) : undefined,
    });
    if (res.code === 200) {
      message.success(t('qa.bug.replySuccess'));
      cancelReply();
      await loadComments(bugData.value.id);
      if (!expandedReplyIds.value.has(cmt.id)) {
        expandedReplyIds.value = new Set([...expandedReplyIds.value, cmt.id]);
      }
    }
  } catch (e) { console.error(e); }
  finally { commentSaving.value = false; }
};

const startEditComment = (cmt: any) => {
  editingCommentId.value = cmt.id;
  editingContent.value = cmt.content;
};

const saveEditComment = async (cmt: any) => {
  if (isEmptyRichContent(editingContent.value)) return;
  commentSaving.value = true;
  try {
    const res: any = await saveBugComment({
      ...cmt,
      content: editingContent.value.trim(),
    });
    if (res.code === 200) {
      message.success(t('qa.bug.modifySuccess'));
      editingCommentId.value = null;
      await loadComments(bugData.value.id);
    }
  } catch (e) { console.error(e); }
  finally { commentSaving.value = false; }
};

const handleDeleteComment = async (cmt: any) => {
  try {
    const res: any = await deleteBugComment(cmt.id);
    if (res.code === 200) {
      message.success(t('qa.bug.deleteSuccess'));
      await loadComments(bugData.value.id);
    }
  } catch (e) { console.error(e); }
};

const toggleReplies = (cmtId: number) => {
  const next = new Set(expandedReplyIds.value);
  if (next.has(cmtId)) {
    next.delete(cmtId);
  } else {
    next.add(cmtId);
  }
  expandedReplyIds.value = next;
};

// 变更历史
const historyList = ref<any[]>([]);

// 关联用例
const linkedCaseList = ref<any[]>([]);
const caseLoading = ref(false);
const caseSelectVisible = ref(false);
const caseKeyword = ref('');
const caseOptions = ref<any[]>([]);
const caseSearching = ref(false);
const casePagination = ref({ current: 1, pageSize: 10, total: 0 });
const tempSelectedCaseIds = ref<number[]>([]);
const caseBinding = ref(false);
const moduleKeyword = ref('');
const moduleTree = ref<any[]>([]);
const selectedModuleKeys = ref<(string | number)[]>([]);
const selectedModuleId = ref<number | undefined>(undefined);

const filteredModuleTree = computed(() => {
  if (!moduleKeyword.value) return moduleTree.value;
  const filter = (nodes: any[]): any[] => {
    return nodes.reduce((acc, node) => {
      const children = node.children ? filter(node.children) : [];
      if (node.moduleName.includes(moduleKeyword.value) || children.length) {
        acc.push({ ...node, children });
      }
      return acc;
    }, []);
  };
  return filter(moduleTree.value);
});

const openCaseSelectDrawer = async () => {
  caseSelectVisible.value = true;
  tempSelectedCaseIds.value = [];
  caseKeyword.value = '';
  casePagination.value.current = 1;
  selectedModuleId.value = undefined;
  selectedModuleKeys.value = [];
  await loadModuleTree();
  await searchCases();
  await loadLinkedCases();
  // 预选已关联的用例
  tempSelectedCaseIds.value = linkedCaseList.value.map((tc: any) => tc.id);
};

const loadModuleTree = async () => {
  const pid = projectStore.getProjectId as number;
  if (!pid) return;
  try {
    const res: any = await getQaModuleTree(pid, 'CASE');
    moduleTree.value = res.data || [];
  } catch (e) { console.error(e); }
};

const handleModuleSelect = (keys: (string | number)[], data: any) => {
  selectedModuleKeys.value = keys;
  selectedModuleId.value = data?.id !== undefined ? Number(data.id) : undefined;
  casePagination.value.current = 1;
  searchCases();
};

const close = () => {
  emit('update:visible', false);
};

const handleTabChange = (key: string | number) => {
  const k = String(key);
  if (k === 'comments' && props.bugId) loadComments(props.bugId);
  if (k === 'history' && props.bugId) loadHistory(props.bugId);
  if (k === 'case' && props.bugId) loadLinkedCases();
};

const loadDetail = async (id: number) => {
  loading.value = true;
  try {
    const res: any = await getBugDetail(id);
    if (res.code === 200 && res.data) {
      bugData.value = res.data;
    }
  } catch (e) {
    console.error(e);
  } finally {
    loading.value = false;
  }
};

const loadComments = async (bugId: number) => {
  try {
    const res: any = await getBugCommentList(bugId);
    commentList.value = res.data || [];
  } catch (e) {
    console.error(e);
  }
};

const loadHistory = async (bugId: number) => {
  try {
    const res: any = await getBugOperationLogList(bugId);
    historyList.value = res.data || [];
  } catch (e) {
    console.error(e);
  }
};

const loadLinkedCases = async () => {
  if (!props.bugId) return;
  caseLoading.value = true;
  try {
    const res: any = await getBugLinkedCases(props.bugId);
    linkedCaseList.value = res.data || [];
  } catch (e) {
    console.error(e);
  } finally {
    caseLoading.value = false;
  }
};

const handleSaveComment = async () => {
  if (isEmptyRichContent(newComment.value)) {
    message.warning(t('qa.bug.commentEmpty'));
    return;
  }
  commentSaving.value = true;
  try {
    const content = newComment.value.trim();
    const mentionIds = extractMentionIds(content);
    const res: any = await saveBugComment({
      bugId: bugData.value.id,
      parentId: 0,
      content,
      mentionUserIds: mentionIds.length ? JSON.stringify(mentionIds) : undefined,
    });
    if (res.code === 200) {
      message.success(t('qa.bug.commentSuccess'));
      newComment.value = '';
      commentEditorActive.value = false;
      await loadComments(bugData.value.id);
    }
  } catch (e) {
    console.error(e);
  } finally {
    commentSaving.value = false;
  }
};

// 关联用例搜索
const searchCases = async () => {
  caseSearching.value = true;
  try {
    const res: any = await getTestCaseList(
      projectStore.getProjectId as number,
      selectedModuleId.value,
      undefined, undefined,
      caseKeyword.value || undefined, undefined,
      casePagination.value.current, casePagination.value.pageSize,
      undefined, undefined
    );
    caseOptions.value = res.data?.records || [];
    casePagination.value.total = res.data?.total || 0;
  } catch (e) {
    console.error(e);
  } finally {
    caseSearching.value = false;
  }
};

const onCaseSelectionChange = (keys: (string | number)[]) => {
  tempSelectedCaseIds.value = keys as number[];
};

const onCasePageChange = (page: number) => {
  casePagination.value.current = page;
  searchCases();
};

const handleBindCases = async () => {
  if (tempSelectedCaseIds.value.length === 0) {
    message.warning(t('qa.bug.selectCasesRequired'));
    return;
  }
  caseBinding.value = true;
  try {
    const res: any = await bindBugCases(bugData.value.id, tempSelectedCaseIds.value);
    if (res.code === 200) {
      message.success(t('qa.bug.linkSuccess'));
      caseSelectVisible.value = false;
      await loadLinkedCases();
      emit('refresh');
    }
  } catch (e) {
    console.error(e);
  } finally {
    caseBinding.value = false;
  }
};

const handleUnbindCase = async (testCaseId: number) => {
  try {
    const res: any = await unbindBugCase(bugData.value.id, testCaseId);
    if (res.code === 200) {
      message.success(t('qa.bug.unbindSuccess'));
      await loadLinkedCases();
      emit('refresh');
    }
  } catch (e) {
    console.error(e);
  }
};

// 辅助函数
const parseTags = (tags: any): string[] => {
  if (Array.isArray(tags)) return tags;
  if (typeof tags === 'string') return tags.split(',').filter((t: string) => t.trim());
  return [];
};

const formatTime = (time: string | undefined) => {
  if (!time) return '-';
  return time.replace('T', ' ').substring(0, 19);
};

const severityText = (severity: string) => {
  const map: Record<string, string> = { FATAL: t('qa.bug.severity.fatal'), SERIOUS: t('qa.bug.severity.serious'), NORMAL: t('qa.bug.severity.normal'), TIPS: t('qa.bug.severity.tips') };
  return map[severity] || severity;
};

const bugStatusColor = (status: string) => {
  const map: Record<string, string> = {
    NEW: 'red', CONFIRMED: 'orange', FIXING: 'gold', FIXED: 'blue', VERIFIED: 'cyan', CLOSED: 'gray', REJECTED: 'gray',
  };
  return map[status] || 'gray';
};

const bugStatusText = (status: string) => {
  const map: Record<string, string> = {
    NEW: t('qa.bug.status.new'), CONFIRMED: t('qa.bug.status.confirmed'), FIXING: t('qa.bug.status.fixing'), FIXED: t('qa.bug.status.fixed'), VERIFIED: t('qa.bug.status.verified'), CLOSED: t('qa.bug.status.closed'), REJECTED: t('qa.bug.status.rejected'),
  };
  return map[status] || status;
};

const fieldNameText = (fieldName: string) => {
  const map: Record<string, string> = {
    title: t('qa.bug.name'), severity: t('qa.bug.severity'), priority: t('qa.bug.priority'), status: t('qa.bug.status'),
    assigneeId: t('qa.bug.handler'), moduleId: t('qa.bug.belongModule'), environment: t('qa.bug.environment'),
    deadline: t('qa.bug.deadline'), fixedVersion: t('qa.bug.fixedVersion'), closeReason: t('qa.bug.closeReason'),
    testCaseId: t('qa.bug.linkCase'), requirementId: t('qa.bug.linkReq'),
  };
  return map[fieldName] || fieldName;
};

const displayValue = (fieldName: string, value: string | undefined) => {
  if (!value) return '-';
  if (fieldName === 'status') return bugStatusText(value);
  if (fieldName === 'severity') return severityText(value);
  return value;
};

const AVATAR_COLORS = [
  '#165dff', '#00b42a', '#ff7d00', '#f53f3f', '#722ed1', '#0fc6c2', '#eb2f96', '#86909c',
];
const avatarColor = (name: string) => {
  const s = name || '?';
  let h = 0;
  for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) >>> 0;
  return AVATAR_COLORS[h % AVATAR_COLORS.length];
};

const avatarText = (name: string) =>
  (name || '?').trim().charAt(0).toUpperCase();

const relativeTime = (timeStr: string) => {
  if (!timeStr) return '';
  const date = new Date(timeStr.replace(' ', 'T'));
  if (isNaN(date.getTime())) return timeStr;
  const now = new Date();
  const diff = Math.floor((now.getTime() - date.getTime()) / 1000);
  if (diff < 60) return t('qa.bug.timeJustNow');
  if (diff < 3600) return t('qa.bug.timeMinutesAgo', { n: Math.floor(diff / 60) });
  if (diff < 86400) return t('qa.bug.timeHoursAgo', { n: Math.floor(diff / 3600) });
  if (diff < 2592000) return t('qa.bug.timeDaysAgo', { n: Math.floor(diff / 86400) });
  return timeStr;
};

watch(
  () => props.visible,
  (val) => {
    if (val && props.bugId) {
      tabKey.value = props.activeTab || 'info';
      commentList.value = [];
      historyList.value = [];
      linkedCaseList.value = [];
      newComment.value = '';
      commentEditorActive.value = false;
      commentSaving.value = false;
      editingCommentId.value = null;
      replyParentId.value = null;
      replyTarget.value = null;
      replyContent.value = '';
      expandedReplyIds.value = new Set();
      flashCommentId.value = null;
      tempSelectedCaseIds.value = [];
      caseKeyword.value = '';
      caseOptions.value = [];
      casePagination.value.current = 1;
      loadDetail(props.bugId);
      loadComments(props.bugId);
      loadHistory(props.bugId);
      loadLinkedCases();
    }
  },
  { immediate: true },
);

// 评论高亮闪烁：消息跳转时定位并闪烁指定评论
watch(
  () => props.highlightCommentId,
  (id) => {
    if (!id) return;
    tabKey.value = 'comments';
    // 等待评论列表加载完成
    nextTick(() => {
      setTimeout(() => {
        // 如果目标评论是回复，找到其父评论并展开回复列表
        const parent = commentTree.value.find(
          (c: any) => c.replies?.some((r: any) => r.id === id)
        );
        if (parent && !expandedReplyIds.value.has(parent.id)) {
          expandedReplyIds.value = new Set([
            ...expandedReplyIds.value,
            parent.id,
          ]);
        }
        // 触发闪烁
        flashCommentId.value = id;
        setTimeout(() => {
          flashCommentId.value = null;
        }, 3000);
        // 滚动到评论位置
        nextTick(() => {
          const el = document.getElementById('bdd-comment-' + id);
          if (el) el.scrollIntoView({ behavior: 'smooth', block: 'center' });
        });
      }, 500);
    });
  },
  { immediate: true }
);


</script>

<style scoped lang="less">
.bdd-header {
  display: flex;
  align-items: center;
  gap: 8px;
  .bdd-code {
    font-size: 13px;
    color: var(--color-text-3);
  }
  .bdd-title-text {
    font-size: 15px;
    font-weight: 600;
  }
}

.bdd-tabs {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;

  :deep(.ant-tabs-nav) {
    flex-shrink: 0;
  }

  :deep(.ant-tabs-body-holder) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
    overflow: hidden;
  }

  :deep(.ant-tabs-body) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
    overflow: hidden;
  }

  :deep(.ant-tabs-content) {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    padding-top: 8px;
  }
}

.case-select-tree-scroll {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.tab-count {
  display: inline-block;
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  margin-left: 4px;
  font-size: 11px;
  line-height: 16px;
  text-align: center;
  color: #fff;
  background: rgb(var(--arcoblue-6));
  border-radius: 8px;
}

/* 基本信息 - 单列 inline editing */
.bdd-info-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.bdd-field-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
  border-bottom: 1px solid var(--color-fill-2);
}
.bdd-field-label {
  font-size: 13px;
  color: var(--color-text-3);
  white-space: nowrap;
  width: 70px;
  flex-shrink: 0;
}
.bdd-field-control {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 4px;
}
.bdd-field-value {
  font-size: 13px;
  color: var(--color-text-1);
}
.bdd-field-actions {
  display: flex;
  gap: 4px;
  flex-shrink: 0;
}

/* 详情 tab 工具栏 */
.bdd-detail-toolbar {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  min-height: 32px;
}
.bdd-editing-tip {
  font-size: 13px;
  color: rgb(var(--arcoblue-6));
  margin-right: auto;
}

/* 详情 */
.bdd-detail {
  .bdd-section {
    margin-bottom: 20px;
  }
  .bdd-section-title {
    font-size: 14px;
    font-weight: 600;
    margin-bottom: 8px;
    padding-left: 8px;
    border-left: 3px solid rgb(var(--arcoblue-6));
    line-height: 1.4;
  }
}

/* 用例 */
.bdd-case {
  .bdd-case-toolbar {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 12px;
  }
  .bdd-case-tip {
    font-size: 13px;
    color: var(--color-text-3);
  }
}

/* 评论 */
.bdd-comments {
  .bdd-comment-list {
    margin-bottom: 16px;
  }
  .bdd-comment-item {
    display: flex;
    gap: 10px;
    margin-bottom: 12px;
  }
  .bdd-comment-flash {
    animation: bdd-comment-flash 0.8s ease-in-out 3;
    :deep(.w-e-text-container) {
      background-color: transparent !important;
    }
  }
  @keyframes bdd-comment-flash {
    0%, 100% { background: transparent; }
    50% { background: var(--color-primary-light-1); }
  }
  .bdd-reply-item {
    display: flex;
    gap: 8px;
    margin-bottom: 8px;
  }
  .bdd-comment-main {
    flex: 1;
    min-width: 0;
  }
  .bdd-comment-head {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-bottom: 4px;
  }
  .bdd-comment-actions {
    display: flex;
    gap: 4px;
    margin-left: auto;
  }
  .bdd-comment-user {
    font-size: 13px;
    font-weight: 500;
  }
  .bdd-comment-time {
    font-size: 12px;
    color: var(--color-text-3);
  }
  .bdd-comment-text {
    font-size: 13px;
    line-height: 1.5;
    word-break: break-all;
  }
  .bdd-comment-edit-input {
    display: flex;
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
  }
  .bdd-reply-list {
    margin-top: 8px;
    padding-left: 8px;
    border-left: 2px solid var(--color-fill-3);
  }
  .bdd-reply-toggle {
    margin-top: 4px;
    font-size: 12px;
    color: rgb(var(--arcoblue-6));
    cursor: pointer;
    user-select: none;
  }
  .bdd-reply-input {
    display: flex;
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
    margin-top: 8px;
  }
  .bdd-reply-cancel {
    margin-left: 4px;
  }
  .bdd-comment-input-bar {
    position: sticky;
    bottom: 0;
    z-index: 10;
    display: flex;
    flex-direction: column;
    gap: 8px;
    align-items: stretch;
    margin-top: 12px;
    padding: 8px 0;
    background-color: var(--color-bg-2);
    border-top: 1px solid var(--color-fill-2);
  }
  .bdd-edit-actions,
  .bdd-reply-actions,
  .bdd-comment-input-actions {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-top: 4px;
  }
}

/* 变更历史 */
.bdd-history {
  .bdd-history-head {
    margin-bottom: 4px;
  }
  .bdd-history-time {
    font-size: 12px;
    color: var(--color-text-3);
  }
  .bdd-history-content {
    font-size: 13px;
    line-height: 1.6;
  }
  .bdd-history-field {
    font-weight: 600;
  }
  .bdd-history-old {
    color: var(--color-text-3);
  }
  .bdd-history-new {
    color: rgb(var(--arcoblue-6));
  }
}

.severity-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 3px;
  font-size: 12px;
  font-weight: 500;
  &.fatal { background: #fee; color: #e11d48; }
  &.serious { background: #fff3e0; color: #f77; }
  &.normal { background: #e8f5e9; color: #4caf50; }
  &.tips { background: #f0f0f0; color: #999; }
}

/* 关联用例抽屉布局 */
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
</style>
