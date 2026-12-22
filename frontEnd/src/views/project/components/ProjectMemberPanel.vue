<template>
  <div class="project-member-panel">
    <Card class="member-card" variant="borderless">
      <template #title>
        <div class="panel-title">
          项目成员
          <span class="panel-sub">管理本项目的成员与项目管理员</span>
        </div>
      </template>
      <template #extra>
        <Button v-if="canManage" type="primary" @click="openInvite()">
          <template #icon>
            <PersonAddOutline/>
          </template>
          邀请项目成员
        </Button>
      </template>

      <div class="table-fill">
        <LoadError v-if="loadError" @retry="loadMembers"/>
        <Table
          v-else
          size="middle"
          :columns="columns"
          :data-source="sortedMembers"
          :loading="loading"
          :pagination="false"
          row-key="userId"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'user'">
              <Space :size="4">
                <span>{{ record.nickname || record.username }}</span>
                <span v-if="record.username" class="pm-username">({{ record.username }})</span>
                <Tag v-if="String(record.userId) === String(loginUserId)">我</Tag>
              </Space>
            </template>
            <template v-else-if="column.key === 'role'">
              <div style="display: inline-flex; align-items: center; gap: 4px">
                <Tag :color="record.roleCode === 'project_admin' ? 'red' : 'blue'">{{ record.roleName || record.roleCode || '-' }}</Tag>
                <Tag v-if="record.projectCreator" color="orange">项目创建者</Tag>
                <Tag v-else-if="record.teamAdmin">团队管理员</Tag>
              </div>
            </template>
            <template v-else-if="column.key === 'operations'">
              <template v-if="canManage">
                <Space :size="4">
                  <Button v-if="canAssignRow(record)" size="small" type="text" @click="openAssign(record)">
                    <template #icon>
                      <PersonOutline/>
                    </template>
                    分配角色
                  </Button>
                  <Popconfirm v-if="canRemove(record)"
                              :title="`确定将成员「${record.nickname || record.username}」从本项目移除吗？移除后其将无法访问本项目。`"
                              @confirm="handleRemove(record)">
                    <Button size="small" type="text" danger>移除</Button>
                  </Popconfirm>
                  <Tooltip v-else title="项目管理员/团队管理员不可移除">
                    <Button size="small" type="text" danger disabled>移除</Button>
                  </Tooltip>
                </Space>
              </template>
              <span v-else>-</span>
            </template>
          </template>
        </Table>
      </div>
    </Card>

    <!-- 分配项目角色弹窗 -->
    <Modal
      v-model:open="assignVisible"
      title="分配项目角色"
      :mask-closable="false"
      ok-text="确定"
      cancel-text="取消"
      @ok="handleAssignOkWrapper"
    >
      <Form ref="formRef" :model="form" layout="vertical">
        <FormItem label="成员">
          <span class="assign-target">{{ assignTargetName || '-' }}</span>
        </FormItem>
        <FormItem
          label="项目角色"
          name="roleId"
          :rules="[{ required: true, message: '请选择项目角色', trigger: ['change', 'blur'] }]"
        >
          <Select v-model:value="form.roleId" :options="assignRoleOptions" placeholder="选择自定义模板角色"/>
        </FormItem>
      </Form>
    </Modal>

    <!-- 邀请项目成员弹窗 -->
    <Modal
      v-model:open="inviteVisible"
      title="邀请项目成员"
      :mask-closable="false"
      ok-text="确定"
      cancel-text="取消"
      @ok="handleInviteOkWrapper"
    >
      <Form ref="inviteFormRef" :model="inviteForm" layout="vertical">
        <FormItem
          label="选择成员"
          name="userIds"
          :rules="[{ required: true, message: '请选择要邀请的成员', trigger: ['change', 'blur'] }]"
        >
          <Select
            v-model:value="inviteForm.userIds"
            mode="multiple"
            show-search
            option-filter-prop="label"
            :options="inviteCandidateOptions"
            placeholder="从团队成员中选择（已排除超管/团队管理员/已加入成员）"
            :max-tag-count="3"
          />
          <template #extra>
            <span v-if="!inviteCandidateOptions.length" style="color: #86909c">
              当前团队暂无可邀请的成员
            </span>
          </template>
        </FormItem>
        <FormItem
          label="项目角色"
          name="roleId"
          :rules="[{ required: true, message: '请选择项目角色', trigger: ['change', 'blur'] }]"
        >
          <Select v-model:value="inviteForm.roleId" :options="inviteRoleOptions" placeholder="为被邀请成员指定项目角色"/>
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { App, Button, Card, Form, FormItem, Modal, Popconfirm, Select, Space, Table, Tag, Tooltip } from 'antdv-next';
import { PersonAddOutline, PersonOutline } from '@vicons/ionicons5';
import { useUserStore } from '@/store';
import { usePermissionStore } from '@/store/modules/permission';
import {
  getProjectMembers,
  assignProjectRole,
  removeProjectMember,
  isProjectAdmin,
  getProjectRoleOptions,
} from '@/api/MyApi/project';
import { getTeamMembers } from '@/api/MyApi/team';
import { Role } from '@/types/domain/Role';
import useLoadState from '@/hooks/useLoadState';
import LoadError from '@/components/load-error/index.vue';

const props = defineProps<{
  projectId: number;
  teamId?: string | number;
}>();

const userStore = useUserStore();
const permissionStore = usePermissionStore();
const { message } = App.useApp();

const { loading, loadError, track } = useLoadState();
const members = ref<any[]>([]);
const isAdminBackend = ref(false);

// 超管 / 项目管理员 / 团队管理员 可管理
const canManage = computed(
  () =>
    userStore.role === 'super_admin' ||
    isAdminBackend.value ||
    permissionStore.hasPermission('team:member:manage')
);

const loginUserId = computed(() => Number(userStore.id));
const isSuperAdmin = computed(() => userStore.role === 'super_admin');

// 当前登录用户固定显示在列表第一位
const sortedMembers = computed(() => {
  const list = [...members.value];
  const meIndex = list.findIndex(
    (m) => String(m.userId) === String(loginUserId.value)
  );
  if (meIndex > 0) {
    const [me] = list.splice(meIndex, 1);
    list.unshift(me);
  }
  return list;
});

// 非超管不能给自己分配/调整项目角色（防止自我提权）；
// 项目管理员（project.owner_id）的身份来自项目设置，分配角色不会改变其权限，无需展示入口
const canAssignRow = (record: any) => {
  if (record.projectOwner) return false;
  return isSuperAdmin.value || String(record.userId) !== String(loginUserId.value);
};

const columns = [
  { title: '成员', key: 'user' },
  { title: '项目角色', key: 'role' },
  { title: '操作', key: 'operations', width: 220 },
];

// 项目管理员 / 团队管理员 / 团队创建者 / 自己 不可移除（后端也会拦截）；
// 项目创建者不持有特殊身份，可正常移除
const canRemove = (record: any) => {
  if (record.userId === loginUserId.value) return false;
  if (record.projectOwner || record.teamAdmin || record.teamCreator) return false;
  return true;
};

const loadMembers = async () => {
  if (!props.projectId) {
    members.value = [];
    return;
  }
  const res: any = await track(getProjectMembers(props.projectId));
  if (res && res.code !== 200) loadError.value = true;
  members.value = res?.code === 200 && Array.isArray(res.data) ? res.data : [];
};

const loadCanManage = async () => {
  if (!props.projectId) return;
  try {
    const res: any = await isProjectAdmin(props.projectId);
    isAdminBackend.value = res.code === 200 ? !!res.data : false;
  } catch (e) {
    isAdminBackend.value = false;
  }
};

// ===== 分配弹窗 =====
const assignVisible = ref(false);
const formRef = ref<any>(null);
const form = reactive({
  userId: undefined as number | undefined,
  roleId: undefined as number | undefined,
});

const teamMemberOptions = ref<any[]>([]);
const projectRoleOptions = ref<Role[]>([]);
// 项目级角色只有自定义模板；项目管理员唯一来源是 project.owner_id，在项目设置中变更
const inviteRoleOptions = computed(() =>
  projectRoleOptions.value
      .filter((r) => r.scopeType === 'TEMPLATE')
      .map((r) => ({ label: r.name, value: r.id as number }))
);
const assignRoleOptions = inviteRoleOptions;
const assignTargetName = ref('');

const inviteCandidateOptions = computed(() => {
  const projectMemberIds = new Set(members.value.map((m) => String(m.userId)));
  return teamMemberOptions.value
      .filter(
          (m: any) =>
              !m.superAdmin &&
              m.status === 1 &&
              m.roleCode !== 'admin' &&
              m.roleCode !== 'team_admin' &&
              String(m.userId) !== String(loginUserId.value) &&
              !projectMemberIds.has(String(m.userId))
      )
      .map((m: any) => ({
        label: `${m.nickname || m.username}${m.username ? `（${m.username}）` : ''}`,
        value: m.userId,
      }));
});

const loadAssignOptions = async () => {
  if (!props.teamId && props.teamId !== 0) {
    teamMemberOptions.value = [];
    projectRoleOptions.value = [];
    message.warning('未获取到团队信息，请稍后重试');
    return;
  }
  // 候选成员：本团队成员（排除超管）
  try {
    const res: any = await getTeamMembers(props.teamId);
    teamMemberOptions.value =
      res.code === 200 && Array.isArray(res.data)
        ? res.data.filter((m: any) => !m.superAdmin && m.status === 1)
        : [];
  } catch (e) {
    teamMemberOptions.value = [];
  }
  // 项目级角色：仅自定义模板（项目管理员走 project.owner_id，不在此分配）；
  // 走项目级接口，项目管理员（非团队管理员）也可用，避免团队级 /roles 403
  try {
    const res: any = await getProjectRoleOptions(props.projectId);
    const all: Role[] = res.code === 200 && res.data ? res.data : [];
    projectRoleOptions.value = all.filter((r) => r.scopeType === 'TEMPLATE');
  } catch (e) {
    projectRoleOptions.value = [];
  }
};

const openAssign = async (record: any) => {
  form.userId = record.userId;
  form.roleId = record.roleId;
  assignTargetName.value = record.nickname || record.username || '';
  await loadAssignOptions();
  assignVisible.value = true;
};

// 返回 false 阻止弹窗关闭
const handleAssignSubmit = async () => {
  try {
    await formRef.value?.validate();
  } catch {
    return false;
  }
  try {
    const res: any = await assignProjectRole({
      projectId: props.projectId,
      userId: form.userId as number,
      roleId: form.roleId as number,
    });
    if (res.code === 200) {
      message.success('分配成功');
      await loadMembers();
      return true;
    }
    message.error(res.msg || '分配失败');
    return false;
  } catch (e) {
    console.error(e);
    message.error('分配失败');
    return false;
  }
};

const handleAssignOkWrapper = async () => {
  const ok = await handleAssignSubmit();
  if (ok !== false) {
    assignVisible.value = false;
  }
};

// ===== 邀请项目成员 =====
const inviteVisible = ref(false);
const inviteFormRef = ref<any>(null);
const inviteForm = reactive({
  userIds: [] as number[],
  roleId: undefined as number | undefined,
});

const openInvite = async () => {
  inviteForm.userIds = [];
  inviteForm.roleId = undefined;
  await loadAssignOptions();
  // 默认选中内置只读模板「项目成员」，新成员至少有全项目查看权限
  const defaultRole = projectRoleOptions.value.find(
    (r) => r.code === 'project_member'
  );
  inviteForm.roleId = (defaultRole?.id ?? projectRoleOptions.value[0]?.id) as
    | number
    | undefined;
  inviteVisible.value = true;
};

const handleInviteSubmit = async () => {
  try {
    await inviteFormRef.value?.validate();
  } catch {
    return false;
  }
  try {
    for (const uid of inviteForm.userIds) {
      // eslint-disable-next-line no-await-in-loop
      await assignProjectRole({
        projectId: props.projectId,
        userId: Number(uid),
        roleId: inviteForm.roleId as number,
      });
    }
    message.success('邀请成功');
    await loadMembers();
    return true;
  } catch (e) {
    console.error(e);
    // 任一失败不会回滚已成功项，需要重新拉取列表核对
    await loadMembers();
    return false;
  }
};

const handleInviteOkWrapper = async () => {
  const ok = await handleInviteSubmit();
  if (ok !== false) {
    inviteVisible.value = false;
  }
};

const handleRemove = async (record: any) => {
  try {
    const res: any = await removeProjectMember({
      projectId: props.projectId,
      userId: record.userId,
    });
    if (res.code === 200) {
      message.success('已移除');
      await loadMembers();
    } else {
      message.error(res.msg || '移除失败');
    }
  } catch (e) {
    console.error(e);
    message.error('移除失败');
  }
};

watch(
  () => props.projectId,
  () => {
    loadMembers();
    loadCanManage();
  },
  { immediate: true }
);
</script>

<style lang="less">
/* 表格单元格渲染函数元素不带 scoped 属性，样式挂全局（pm- 前缀防串页） */
.pm-username {
  color: #86909c;
  font-size: 12px;
}
</style>

<style scoped lang="less">
.project-member-panel {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.member-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-shadow: none !important;

  :deep(.ant-card-head) {
    padding: 0 20px;
  }

  :deep(.ant-card-body) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
    overflow: hidden;
    padding: 0 20px 20px;
  }
}

.panel-title {
  font-size: 16px;
  font-weight: 600;
  color: #1d2129;
}

.panel-sub {
  margin-left: 8px;
  font-size: 12px;
  font-weight: 400;
  color: #86909c;
}

.assign-target {
  font-weight: 600;
  color: #1d2129;
}
</style>
