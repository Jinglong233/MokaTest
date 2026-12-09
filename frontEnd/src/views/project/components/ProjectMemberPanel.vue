<template>
  <div class="project-member-panel">
    <div class="panel-header">
      <div class="panel-title">
        项目成员
        <span class="panel-sub">管理本项目的成员与项目管理员</span>
      </div>
      <n-button v-if="canManage" type="primary" @click="openInvite()">
        <template #icon>
          <n-icon :component="PersonAddOutline"/>
        </template>
        邀请项目成员
      </n-button>
    </div>

    <LoadError v-if="loadError" @retry="loadMembers"/>
    <n-data-table
      v-else
      :columns="columns"
      :data="sortedMembers"
      :loading="loading"
      :pagination="false"
      :row-key="(row: any) => row.userId"
    />

    <!-- 分配项目角色弹窗 -->
    <n-modal
      v-model:show="assignVisible"
      preset="dialog"
      title="分配项目角色"
      :mask-closable="false"
      positive-text="确定"
      negative-text="取消"
      @positive-click="handleAssignSubmit"
    >
      <n-form ref="formRef" :model="form" label-placement="top">
        <n-form-item label="成员">
          <span class="assign-target">{{ assignTargetName || '-' }}</span>
        </n-form-item>
        <n-form-item
          label="项目角色"
          path="roleId"
          :rule="[{ required: true, message: '请选择项目角色', trigger: ['change', 'blur'] }]"
        >
          <n-select v-model:value="form.roleId" :options="assignRoleOptions" placeholder="选择自定义模板角色"/>
        </n-form-item>
      </n-form>
    </n-modal>

    <!-- 邀请项目成员弹窗 -->
    <n-modal
      v-model:show="inviteVisible"
      preset="dialog"
      title="邀请项目成员"
      :mask-closable="false"
      positive-text="确定"
      negative-text="取消"
      @positive-click="handleInviteSubmit"
    >
      <n-form ref="inviteFormRef" :model="inviteForm" label-placement="top">
        <n-form-item
          label="选择成员"
          path="userIds"
          :rule="[{ required: true, message: '请选择要邀请的成员', type: 'number', trigger: ['change', 'blur'] }]"
        >
          <n-select
            v-model:value="inviteForm.userIds"
            multiple
            filterable
            :options="inviteCandidateOptions"
            placeholder="从团队成员中选择（已排除超管/团队管理员/已加入成员）"
            :max-tag-count="3"
          />
          <template #feedback>
            <span v-if="!inviteCandidateOptions.length" style="color: var(--color-text-3)">
              当前团队暂无可邀请的成员
            </span>
          </template>
        </n-form-item>
        <n-form-item
          label="项目角色"
          path="roleId"
          :rule="[{ required: true, message: '请选择项目角色', trigger: ['change', 'blur'] }]"
        >
          <n-select v-model:value="inviteForm.roleId" :options="inviteRoleOptions" placeholder="为被邀请成员指定项目角色"/>
        </n-form-item>
      </n-form>
    </n-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, h, reactive, ref, watch } from 'vue';
import type { VNodeChild } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, NTooltip } from 'naive-ui';
import type { DataTableColumns, FormInst } from 'naive-ui';
import { PersonAddOutline, PersonOutline, TrashOutline } from '@vicons/ionicons5';
import { Message } from '@/ui/compat/message';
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
  teamId: string | number;
}>();

const userStore = useUserStore();
const permissionStore = usePermissionStore();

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

const columns: DataTableColumns<any> = [
  {
    title: '成员',
    key: 'user',
    render(row) {
      return h(NSpace, { size: 4, wrap: false }, {
        default: () => [
          h('span', null, row.nickname || row.username),
          row.username ? h('span', { class: 'pm-username' }, `(${row.username})`) : null,
          String(row.userId) === String(loginUserId.value)
            ? h(NTag, { size: 'small', type: 'info' }, { default: () => '我' })
            : null,
        ],
      });
    },
  },
  {
    title: '项目角色',
    key: 'role',
    render(row) {
      const children = [
        h(
            NTag,
            { size: 'small', type: row.roleCode === 'project_admin' ? 'error' : 'info' },
            { default: () => row.roleName || row.roleCode || '-' }
        ),
      ];
      if (row.projectCreator) {
        children.push(h(NTag, { size: 'small', type: 'warning', style: 'margin-left: 4px' }, { default: () => '项目创建者' }));
      } else if (row.teamAdmin) {
        children.push(h(NTag, { size: 'small', style: 'margin-left: 4px' }, { default: () => '团队管理员' }));
      }
      return h('div', { style: 'display: inline-flex; align-items: center; gap: 4px' }, children);
    },
  },
  {
    title: '操作',
    key: 'operations',
    width: 220,
    render(row) {
      if (!canManage.value) return '-';
      const children: VNodeChild[] = [];
      if (canAssignRow(row)) {
        children.push(
            h(NButton, { size: 'small', quaternary: true, onClick: () => openAssign(row) },
                { icon: () => h(PersonOutline, { class: '' }), default: () => '分配角色' })
        );
      }
      if (canRemove(row)) {
        children.push(
            h(NPopconfirm, { onPositiveClick: () => handleRemove(row) }, {
              trigger: () =>
                  h(NButton, { size: 'small', quaternary: true, type: 'error' },
                      { default: () => '移除' }),
              default: () =>
                  `确定将成员「${row.nickname || row.username}」从本项目移除吗？移除后其将无法访问本项目。`,
            })
        );
      } else {
        children.push(
            h(NTooltip, null, {
              trigger: () =>
                  h(NButton, { size: 'small', quaternary: true, type: 'error', disabled: true },
                      { default: () => '移除' }),
              default: () => '项目管理员/团队管理员不可移除',
            })
        );
      }
      return h(NSpace, { size: 4, wrap: false }, { default: () => children });
    },
  },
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
const formRef = ref<FormInst | null>(null);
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
    Message.warning('未获取到团队信息，请稍后重试');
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
      Message.success('分配成功');
      await loadMembers();
      return true;
    }
    Message.error(res.msg || '分配失败');
    return false;
  } catch (e) {
    console.error(e);
    Message.error('分配失败');
    return false;
  }
};

// ===== 邀请项目成员 =====
const inviteVisible = ref(false);
const inviteFormRef = ref<FormInst | null>(null);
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
    Message.success('邀请成功');
    await loadMembers();
    return true;
  } catch (e) {
    console.error(e);
    Message.error('邀请失败');
    return false;
  }
};

const handleRemove = async (record: any) => {
  try {
    const res: any = await removeProjectMember({
      projectId: props.projectId,
      userId: record.userId,
    });
    if (res.code === 200) {
      Message.success('已移除');
      await loadMembers();
    } else {
      Message.error(res.msg || '移除失败');
    }
  } catch (e) {
    console.error(e);
    Message.error('移除失败');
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
  color: var(--color-text-3);
  font-size: 12px;
}
</style>

<style scoped lang="less">
.project-member-panel {
  padding: 4px 0;
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.panel-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--color-text-1);
}

.panel-sub {
  margin-left: 8px;
  font-size: 12px;
  font-weight: 400;
  color: var(--color-text-3);
}

.assign-target {
  font-weight: 600;
  color: var(--color-text-1);
}
</style>
