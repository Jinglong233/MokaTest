<template>
  <div class="user-manager" :class="{ embedded: embeddedInWorkspace }">
    <!-- 顶部标题 -->
    <div class="page-header">
      <n-space v-if="!embeddedInWorkspace">
        <span class="page-title">{{ viewMode === 'all' ? '全部用户' : '团队用户管理' }}</span>
      </n-space>
      <n-space v-else></n-space>
      <n-button
        v-permission="'team:member:manage'"
        v-if="viewMode === 'team' && !isPersonalTeam"
        type="primary"
        round
        @click="openInviteModal"
      >
        <template #icon>
          <n-icon :component="AddOutline"/>
        </template>
        邀请成员
      </n-button>
    </div>

    <!-- 个人团队提示 -->
    <n-alert
      v-if="viewMode === 'team' && isPersonalTeam"
      type="warning"
      style="margin-bottom: 16px"
    >
      当前为个人团队（个人工作空间），不支持邀请其他成员。如需多人协作，请创建正式团队。
    </n-alert>

    <!-- 视图由角色决定：超管=全部用户(平台级)，团队管理员=团队成员；无需手动切换 -->

    <!-- 团队成员视图 -->
    <div v-if="viewMode === 'team'">
      <!-- 搜索栏 -->
      <n-card class="search-card">
        <n-form :model="queryForm" inline label-placement="left">
          <n-form-item label="关键词" path="keyword">
            <n-input
              v-model:value="queryForm.keyword"
              placeholder="用户名/昵称"
              clearable
              @keydown.enter="handleSearch"
            />
          </n-form-item>
          <n-form-item label="角色" path="roleId">
            <n-select
              v-model:value="queryForm.roleId"
              :options="roleSelectOptions"
              placeholder="全部角色"
              clearable
              style="width: 160px"
              @update:value="handleSearch"
            />
          </n-form-item>
          <n-form-item label="状态" path="status">
            <n-select
              v-model:value="queryForm.status"
              :options="statusOptions"
              placeholder="全部状态"
              clearable
              style="width: 140px"
              @update:value="handleSearch"
            />
          </n-form-item>
          <n-form-item :show-label="false">
            <n-space :size="8">
              <n-button type="primary" @click="handleSearch">
                <template #icon>
                  <n-icon :component="SearchOutline"/>
                </template>
                搜索
              </n-button>
              <n-button @click="handleReset">重置</n-button>
            </n-space>
          </n-form-item>
        </n-form>
      </n-card>

      <!-- 成员表格 -->
      <n-card class="table-card">
        <LoadError v-if="loadError" @retry="loadData"/>
        <n-data-table
          v-else
          :columns="columns"
          :data="filteredList"
          :loading="loading"
          :pagination="pagination"
          @update:page="handlePageChange"
        />
      </n-card>
    </div>

    <!-- 全部用户视图（仅超管可见） -->
    <div v-if="viewMode === 'all' && isSuperAdmin">
      <n-card class="table-card">
        <template #header>
          <n-button type="primary" @click="openCreateUserModal">
            <template #icon>
              <n-icon :component="AddOutline"/>
            </template>
            新建用户
          </n-button>
        </template>
        <LoadError v-if="allUserLoadError" @retry="loadAllUsers"/>
        <n-data-table
          v-if="!allUserLoadError"
          :columns="allUserColumns"
          :data="allUserList"
          :loading="allUserLoading"
          :pagination="allUserPagination"
          @update:page="handleAllUserPageChange"
        />
      </n-card>
    </div>

    <!-- 用户团队角色抽屉（全部用户视图） -->
    <n-drawer v-model:show="teamRoleDrawerVisible" :width="480">
      <n-drawer-content closable>
        <template #header>
          <span v-if="selectedUserForTeams">
            {{ selectedUserForTeams.nickname || selectedUserForTeams.username }}
            的团队角色
          </span>
        </template>
        <n-descriptions
          v-if="selectedUserForTeams"
          :column="1"
          label-placement="left"
          style="margin-bottom: 16px"
        >
          <n-descriptions-item label="用户名">{{
            selectedUserForTeams.username
          }}</n-descriptions-item>
          <n-descriptions-item label="昵称">{{
            selectedUserForTeams.nickname || '-'
          }}</n-descriptions-item>
          <n-descriptions-item label="全局角色">
            <n-tag v-if="selectedUserForTeams.role === 'super_admin'" type="error" size="small">
              超级管理员
            </n-tag>
            <n-tag v-else type="info" size="small">普通用户</n-tag>
          </n-descriptions-item>
        </n-descriptions>
        <n-data-table
          v-if="selectedUserForTeams"
          :columns="teamRoleColumns"
          :data="selectedUserForTeams.teams || []"
          :pagination="false"
          size="small"
        />
      </n-drawer-content>
    </n-drawer>

    <!-- 查看详情弹窗 -->
    <n-modal v-model:show="showDetailModal" preset="card" title="用户详情" style="width: 520px">
      <n-descriptions v-if="currentShowUser" :column="1" label-placement="left">
        <n-descriptions-item label="用户名">{{ currentShowUser.username }}</n-descriptions-item>
        <n-descriptions-item label="昵称">{{ currentShowUser.nickname }}</n-descriptions-item>
        <n-descriptions-item label="角色">
          <n-tag :type="currentShowUser.roleCode === 'admin' ? 'error' : 'info'" size="small">
            {{ currentShowUser.roleName || '-' }}
          </n-tag>
        </n-descriptions-item>
        <n-descriptions-item label="状态">
          <n-tag v-if="currentShowUser.status === 1" type="success" size="small">正常</n-tag>
          <n-tag v-else type="error" size="small">禁用</n-tag>
        </n-descriptions-item>
        <n-descriptions-item label="手机">{{ currentShowUser.phone || '-' }}</n-descriptions-item>
        <n-descriptions-item label="邮箱">{{ currentShowUser.email || '-' }}</n-descriptions-item>
        <n-descriptions-item label="加入时间">{{ formatDate(currentShowUser.joinTime) }}</n-descriptions-item>
      </n-descriptions>
    </n-modal>

    <!-- 分配角色弹窗 -->
    <n-modal
      v-model:show="roleModalVisible"
      preset="dialog"
      title="分配角色"
      positive-text="确定"
      negative-text="取消"
      @positive-click="handleRoleSubmit"
    >
      <n-form :model="roleForm" label-placement="left">
        <n-form-item label="用户名">
          <span>{{ roleForm.username }}</span>
        </n-form-item>
        <n-form-item
          label="角色"
          path="roleId"
          :rule="[{ required: true, message: '请选择角色', trigger: ['change', 'blur'] }]"
        >
          <n-select
            v-model:value="roleForm.roleId"
            :options="roleSelectOptions"
            placeholder="请选择角色"
          />
        </n-form-item>
      </n-form>
    </n-modal>

    <!-- 邀请成员弹窗 -->
    <n-modal v-model:show="inviteModalVisible" preset="card" title="邀请成员" style="width: 700px">
      <p class="invite-hint">选择用户加入当前团队（作为团队成员），可同时指定加入的项目和项目角色</p>
      <n-form-item label="选择用户" required>
        <n-select
          v-model:value="selectedUserIds"
          multiple
          filterable
          clearable
          :loading="userLoading"
          :max-tag-count="5"
          :options="inviteUserOptions"
          placeholder="请选择要邀请的用户（可多选）"
        >
          <template #header>
            <div style="padding: 6px 12px">
              <n-checkbox
                :checked="isAllUsersSelected"
                :indeterminate="isUserSelectionPartial"
                @update:checked="toggleSelectAllUsers"
              >全选（{{ selectedUserIds.length }}/{{ userOptions.length }}）</n-checkbox>
            </div>
          </template>
        </n-select>
      </n-form-item>
      <n-divider style="margin: 16px 0"/>
      <n-form :model="inviteForm" label-placement="top">
        <n-form-item :show-label="false">
          <n-checkbox v-model:checked="inviteForm.assignProjectRole">
            同时加入项目并分配项目角色（可选）
          </n-checkbox>
        </n-form-item>
        <template v-if="inviteForm.assignProjectRole">
          <n-form-item
            label="选择项目"
            path="projectId"
            :rule="[{ required: true, message: '请选择项目', trigger: ['change', 'blur'] }]"
          >
            <n-select
              v-model:value="inviteForm.projectId"
              :options="projectSelectOptions"
              placeholder="请选择项目（仅当前团队）"
              @update:value="onInviteProjectChange"
            />
          </n-form-item>
          <n-form-item label="选择角色" path="projectRoleId">
            <n-select
              v-model:value="inviteForm.projectRoleId"
              :options="projectRoleSelectOptions"
              placeholder="不选默认为「项目成员」"
              :disabled="!inviteForm.projectId"
              clearable
            />
          </n-form-item>
        </template>
      </n-form>
      <template #footer>
        <n-button @click="inviteModalVisible = false">取消</n-button>
        <n-button
          type="primary"
          style="margin-left: 8px"
          :loading="inviteLoading"
          @click="handleInvite"
        >
          确认邀请
        </n-button>
      </template>
    </n-modal>

    <!-- 新建用户弹窗（仅超管） -->
    <n-modal v-model:show="createUserModalVisible" preset="card" title="新建用户" style="width: 520px">
      <template v-if="!createUserResult">
        <n-form :model="createUserForm" label-placement="top">
          <n-form-item label="用户名" path="username" :rule="usernameRules">
            <n-input
              v-model:value="createUserForm.username"
              placeholder="5-20位，字母、数字、下划线"
            />
          </n-form-item>
          <n-form-item label="昵称" path="nickname">
            <n-input v-model:value="createUserForm.nickname" placeholder="选填"/>
          </n-form-item>
          <n-form-item label="邮箱" path="email">
            <n-input v-model:value="createUserForm.email" placeholder="选填"/>
          </n-form-item>
          <n-form-item label="手机号" path="phone">
            <n-input v-model:value="createUserForm.phone" placeholder="选填"/>
          </n-form-item>
        </n-form>
      </template>
      <template v-else>
        <n-result status="success" title="创建成功"/>
        <div class="pwd-result">
          <p>用户名：<strong>{{ createUserResult.username }}</strong></p>
          <p>
            初始密码：
            <n-text code>{{ createUserResult.password }}</n-text>
            <n-button quaternary size="tiny" @click="copyText(createUserResult.password)">
              <template #icon>
                <n-icon :component="CopyOutline"/>
              </template>
            </n-button>
          </p>
          <p class="pwd-hint">请提醒用户首次登录后修改密码</p>
        </div>
      </template>
      <template #footer>
        <template v-if="!createUserResult">
          <n-button @click="createUserModalVisible = false">取消</n-button>
          <n-button
            type="primary"
            style="margin-left: 8px"
            :loading="createUserLoading"
            @click="handleCreateUser"
          >
            确认创建
          </n-button>
        </template>
        <n-button v-else type="primary" @click="createUserModalVisible = false">关闭</n-button>
      </template>
    </n-modal>

    <!-- 重置密码弹窗（仅超管） -->
    <n-modal v-model:show="resetPwdModalVisible" preset="card" title="重置密码" style="width: 440px">
      <template v-if="!resetPwdResult">
        <p>
          确认重置用户 <strong>{{ resetPwdTarget?.username || '-' }}</strong> 的密码？
        </p>
        <p class="pwd-hint">系统将生成新的随机密码，重置后原密码将失效</p>
      </template>
      <template v-else>
        <n-result status="success" title="重置成功"/>
        <div class="pwd-result">
          <p>用户名：<strong>{{ resetPwdResult.username }}</strong></p>
          <p>
            新密码：
            <n-text code>{{ resetPwdResult.password }}</n-text>
            <n-button quaternary size="tiny" @click="copyText(resetPwdResult!.password)">
              <template #icon>
                <n-icon :component="CopyOutline"/>
              </template>
            </n-button>
          </p>
          <p class="pwd-hint">请提醒用户使用新密码登录</p>
        </div>
      </template>
      <template #footer>
        <template v-if="!resetPwdResult">
          <n-button @click="resetPwdModalVisible = false">取消</n-button>
          <n-button
            type="warning"
            style="margin-left: 8px"
            :loading="resetPwdLoading"
            @click="handleResetPwd"
          >
            确认重置
          </n-button>
        </template>
        <n-button v-else type="primary" @click="resetPwdModalVisible = false">关闭</n-button>
      </template>
    </n-modal>
  </div>
</template>

<script setup lang="ts">
  import { computed, h, onMounted, reactive, ref, resolveDirective, watch, withDirectives } from 'vue';
  import type { Component, VNodeChild } from 'vue';
  import { NButton, NIcon, NPopconfirm, NSpace, NSwitch, NTag, NTooltip } from 'naive-ui';
  import type { DataTableColumns } from 'naive-ui';
  import {
    AddOutline,
    CopyOutline,
    EyeOutline,
    LockClosedOutline,
    PersonOutline,
    SearchOutline,
    StopOutline,
    TrashOutline,
  } from '@vicons/ionicons5';
  import dayjs from 'dayjs';
  import { Message } from '@/ui/compat/message';
  import { Modal } from '@/ui/compat/modal';
  import useTeamStore from '@/store/modules/team';
  import { useUserStore } from '@/store';
  import { usePermissionStore } from '@/store/modules/permission';
  import useLoadState from '@/hooks/useLoadState';
  import LoadError from '@/components/load-error/index.vue';
  import { TeamMemberVO } from '@/types/vo/TeamMemberVO';
  import { UserVO } from '@/types/vo/UserVO';
  import { UserTeamVO } from '@/types/vo/UserTeamVO';
  import { Role } from '@/types/domain/Role';
  import { Team } from '@/types/domain/Team';
  import {
    getTeamMembers,
    updateTeamMemberRole,
    removeTeamMember,
    updateTeamMemberStatus,
    addTeamMember,
    getTeamList,
  } from '@/api/MyApi/team';
  import { getRoleList } from '@/api/MyApi/rbac';
  import { getProjectListByTeamId, getProjectRoleOptions } from '@/api/MyApi/project';
  import { Project } from '@/types/domain/Project';
  import {
    getInviteUserList,
    getUserList,
    getUserInfo,
    adminCreateUser,
    adminResetPwd,
    updateUserStatus,
  } from '@/api/MyApi/user';

  const vPermission = resolveDirective('permission');

  const teamStore = useTeamStore();
  const userStore = useUserStore();
  const permissionStore = usePermissionStore();

  const props = defineProps<{ embeddedInWorkspace?: boolean }>();

  // 当前团队下是否拥有成员管理能力（团队管理员/超管），用于控制管理类按钮与角色列表加载
  const canManageMember = computed(() =>
    permissionStore.hasPermission('team:member:manage')
  );

  // 团队选择器
  const teamOptions = ref<Team[]>([]);
  const currentTeamId = ref<number | undefined>(teamStore.teamId || undefined);

  // 当前团队是否为个人团队（个人工作空间，不支持邀请成员）
  const isPersonalTeam = computed(() => {
    const tid = teamStore.teamId;
    const t = teamOptions.value.find((it) => String(it.id) === String(tid));
    return t?.isPersonal === 1;
  });

  const loadTeams = async () => {
    try {
      const res: any = await getTeamList();
      if (res.code === 200 && res.data) {
        teamOptions.value = res.data;
        // 如果当前没有选中团队，且有团队数据，默认选中第一个
        if (!currentTeamId.value && teamOptions.value.length > 0) {
          currentTeamId.value = teamOptions.value[0].id;
          teamStore.setTeam(
            String(currentTeamId.value),
            teamOptions.value[0].teamName || ''
          );
        }
      }
    } catch (e) {
      console.error(e);
    }
  };

  const loadCurrentUserRole = async () => {
    try {
      const res: any = await getUserInfo();
      if (res.code === 200 && res.data) {
        currentUserRole.value = res.data.role || '';
        // 同步更新 store，方便其他组件使用
        userStore.setInfo(res.data);
      }
    } catch (e) {
      console.error('加载当前用户信息失败', e);
    }
  };

  const handleTeamChange = (teamId: number) => {
    const team = teamOptions.value.find((t) => t.id === teamId);
    if (team) {
      teamStore.setTeam(String(teamId), team.teamName || '');
    }
  };

  // 当前登录用户ID
  const loginUserId = computed(() => Number(userStore.id));

  // 判断是否为当前用户自己
  const isSelf = (userId?: number) => {
    return userId != null && userId === loginUserId.value;
  };

  // 判断目标成员是否为超级管理员（超管不可被移除、禁用、修改角色）
  const isSuperAdminMember = (record?: TeamMemberVO) => {
    return record?.superAdmin === true;
  };

  // 当前登录用户是否为超级管理员
  const currentUserRole = ref<string>('');
  const isSuperAdmin = computed(() => currentUserRole.value === 'super_admin');

  // 视图模式：team-团队成员，all-全部用户
  // 嵌入工作台时保持「团队成员」视图；独立页面时由角色决定默认视图
  const viewMode = ref<'team' | 'all'>(
    props.embeddedInWorkspace ? 'team' : (userStore.role === 'super_admin' ? 'all' : 'team')
  );

  // 角色列表
  const roleList = ref<Role[]>([]);

  // 判断当前用户是否为管理员
  const isAdmin = computed(() => {
    const currentUser = memberList.value.find(
      (m) => m.userId === loginUserId.value
    );
    return currentUser?.roleCode === 'admin' || currentUser?.roleCode === 'team_admin';
  });

  // ========== 搜索表单 ==========
  const queryForm = reactive({
    keyword: '',
    roleId: undefined as number | undefined,
    status: undefined as number | undefined,
  });

  const statusOptions = [
    { label: '正常', value: 1 },
    { label: '禁用', value: 0 },
  ];
  const roleSelectOptions = computed(() =>
    roleList.value.map((r) => ({ label: r.name, value: r.id as number }))
  );

  const handleSearch = () => {
    pagination.page = 1;
  };

  const handleReset = () => {
    queryForm.keyword = '';
    queryForm.roleId = undefined;
    queryForm.status = undefined;
    handleSearch();
  };

  // ========== 表格数据 ==========
  const { loading, loadError, track } = useLoadState();
  const memberList = ref<TeamMemberVO[]>([]);
  const filteredList = computed(() => {
    let list = memberList.value;
    if (queryForm.keyword) {
      const key = queryForm.keyword.toLowerCase();
      list = list.filter(
        (m) =>
          m.username?.toLowerCase().includes(key) ||
          m.nickname?.toLowerCase().includes(key)
      );
    }
    if (queryForm.roleId !== undefined) {
      list = list.filter((m) => m.roleId === queryForm.roleId);
    }
    if (queryForm.status !== undefined) {
      list = list.filter((m) => m.status === queryForm.status);
    }
    return list;
  });

  const pagination = reactive({
    page: 1,
    pageSize: 10,
  });

  const handlePageChange = (page: number) => {
    pagination.page = page;
  };

  // ========== 全部用户（仅超管） ==========
  const {
    loading: allUserLoading,
    loadError: allUserLoadError,
    track: trackAllUsers,
  } = useLoadState();
  const allUserList = ref<UserVO[]>([]);
  const allUserPagination = reactive({
    page: 1,
    pageSize: 10,
  });

  const allUserColumns: DataTableColumns<UserVO> = [
    { title: '用户名', key: 'username' },
    { title: '昵称', key: 'nickname' },
    { title: '邮箱', key: 'email' },
    { title: '手机', key: 'phone' },
    {
      title: '角色',
      key: 'role',
      render(row) {
        const children: VNodeChild[] = [];
        if (row.role === 'super_admin') {
          children.push(h(NTag, { type: 'error', size: 'small' }, { default: () => '超级管理员' }));
        }
        if (row.teams && row.teams.length > 0) {
          children.push(
            h(
              NButton,
              { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openTeamRoleDrawer(row) },
              { default: () => `${row.teams!.length} 个团队` }
            )
          );
        } else if (row.role !== 'super_admin') {
          children.push(h('span', { style: 'color: var(--color-text-3)' }, '-'));
        }
        return h(NSpace, { size: 4, wrap: false }, { default: () => children });
      },
    },
    {
      title: '状态',
      key: 'status',
      render(row) {
        const ok = Number(row.status) === 1;
        return h(
          NTag,
          { type: ok ? 'success' : 'error', size: 'small' },
          { default: () => (ok ? '正常' : '禁用') }
        );
      },
    },
    {
      title: '操作',
      key: 'operations',
      width: 220,
      render(row) {
        return renderAllUserActions(row);
      },
    },
  ];

  // 禁用态操作按钮（带悬浮原因说明）
  const disabledActionBtn = (icon: Component, text: string, tip: string) =>
    h(
      NTooltip,
      null,
      {
        trigger: () =>
          h(
            NButton,
            { size: 'small', quaternary: true, disabled: true },
            { icon: () => h(NIcon, { component: icon }), default: () => text }
          ),
        default: () => tip,
      }
    );

  const renderAllUserActions = (row: UserVO): VNodeChild => {
    const children: VNodeChild[] = [];
    if (row.role === 'super_admin') {
      children.push(disabledActionBtn(LockClosedOutline, '重置密码', '超级管理员密码不可被重置'));
    } else {
      children.push(
        h(
          NButton,
          { size: 'small', quaternary: true, onClick: () => openResetPwdModal(row) },
          { icon: () => h(NIcon, { component: LockClosedOutline }), default: () => '重置密码' }
        )
      );
    }
    const enabled = Number(row.status) === 1;
    if (row.role === 'super_admin') {
      children.push(disabledActionBtn(StopOutline, '禁用', '超级管理员不可被禁用'));
    } else if (String(row.id) === String(loginUserId.value)) {
      children.push(disabledActionBtn(StopOutline, enabled ? '禁用' : '启用', '不能禁用/启用自己'));
    } else {
      children.push(
        h(
          NPopconfirm,
          { onPositiveClick: () => handleToggleUserStatus(row) },
          {
            trigger: () =>
              h(
                NButton,
                { size: 'small', quaternary: true, type: enabled ? 'error' : 'success' },
                {
                  icon: () => h(NIcon, { component: StopOutline }),
                  default: () => (enabled ? '禁用' : '启用'),
                }
              ),
            default: () =>
              enabled
                ? '禁用后该用户将无法登录，现有会话立即失效，确定禁用吗？'
                : '确定启用该用户吗？',
          }
        )
      );
    }
    return h(NSpace, { size: 4, wrap: false }, { default: () => children });
  };

  // 用户团队角色抽屉
  const teamRoleDrawerVisible = ref(false);
  const selectedUserForTeams = ref<UserVO | null>(null);

  const openTeamRoleDrawer = (record: UserVO) => {
    selectedUserForTeams.value = record;
    teamRoleDrawerVisible.value = true;
  };

  const teamRoleColumns: DataTableColumns<UserTeamVO> = [
    { title: '团队名称', key: 'teamName' },
    {
      title: '角色',
      key: 'roleName',
      render(row) {
        return h(
          NTag,
          { type: getRoleTagType(row.roleCode), size: 'small' },
          { default: () => row.roleName || row.roleCode || '-' }
        );
      },
    },
    {
      title: '状态',
      key: 'status',
      width: 80,
      render(row) {
        return h(
          NTag,
          { type: row.status === 1 ? 'success' : 'error', size: 'small' },
          { default: () => (row.status === 1 ? '正常' : '禁用') }
        );
      },
    },
  ];

  // 角色标签（naive 原生 type）
  const getRoleTagType = (roleCode?: string) => {
    switch (roleCode) {
      case 'admin':
      case 'team_admin':
        return 'error';
      case 'test_leader':
        return 'warning';
      case 'tester':
        return 'info';
      case 'developer':
      case 'readonly':
        return 'default';
      default:
        return 'info';
    }
  };

  const handleAllUserPageChange = (page: number) => {
    allUserPagination.page = page;
  };

  const loadAllUsers = async () => {
    if (!isSuperAdmin.value) return;
    const res: any = await trackAllUsers(getUserList());
    if (res?.code === 200 && res.data) {
      allUserList.value = res.data;
    } else {
      allUserList.value = [];
      if (res) allUserLoadError.value = true;
    }
  };

  // 切换视图模式时加载对应数据
  watch(
    () => viewMode.value,
    (mode) => {
      if (mode === 'all') {
        loadAllUsers();
      }
    }
  );

  // 成员表格渲染：状态列（超管/本人/团队管理员禁用，带悬浮说明）
  const renderStatusSwitch = (row: TeamMemberVO): VNodeChild => {
    const sw = (disabled: boolean) =>
      h(NSwitch, {
        size: 'small',
        value: row.status === 1,
        disabled,
        'onUpdate:value': (val: boolean) => handleStatusChange(row, val),
      });
    if (isSuperAdminMember(row)) {
      return h(NTooltip, null, { trigger: () => sw(true), default: () => '超级管理员不可被禁用' });
    }
    if (isSelf(row.userId)) {
      return h(NTooltip, null, { trigger: () => sw(true), default: () => '不能操作自己的状态' });
    }
    if (row.teamOwner) {
      return h(NTooltip, null, {
        trigger: () => sw(true),
        default: () => '团队管理员不可被禁用，请先在团队设置中变更团队管理员',
      });
    }
    return sw(!isAdmin.value);
  };

  // 成员表格渲染：操作列
  const renderMemberActions = (row: TeamMemberVO): VNodeChild => {
    const children: VNodeChild[] = [
      h(
        NButton,
        { size: 'small', quaternary: true, onClick: () => viewUserInfo(row) },
        { icon: () => h(NIcon, { component: EyeOutline }), default: () => '查看' }
      ),
    ];
    if (canManageMember.value) {
      if (isSuperAdminMember(row)) {
        children.push(disabledActionBtn(PersonOutline, '分配角色', '超级管理员角色不可修改'));
      } else if (row.teamOwner) {
        children.push(
          disabledActionBtn(PersonOutline, '分配角色', '团队管理员的角色不可修改（其管理员身份来自团队设置）')
        );
      } else if (!isSelf(row.userId)) {
        children.push(
          withDirectives(
            h(
              NButton,
              { size: 'small', quaternary: true, onClick: () => openRoleModal(row) },
              { icon: () => h(NIcon, { component: PersonOutline }), default: () => '分配角色' }
            ),
            [[vPermission, 'team:role:manage']]
          )
        );
      }

      if (isSuperAdminMember(row)) {
        children.push(disabledActionBtn(TrashOutline, '移除', '超级管理员不可被移除'));
      } else if (row.teamOwner) {
        children.push(
          disabledActionBtn(TrashOutline, '移除', '团队管理员不可被移除，请先在团队设置中变更团队管理员')
        );
      } else if (isSelf(row.userId)) {
        children.push(disabledActionBtn(TrashOutline, '移除', '不能移除自己'));
      } else {
        children.push(
          h(
            NPopconfirm,
            { onPositiveClick: () => handleRemove(row) },
            {
              trigger: () =>
                withDirectives(
                  h(
                    NButton,
                    { size: 'small', quaternary: true, type: 'error' },
                    { icon: () => h(NIcon, { component: TrashOutline }), default: () => '移除' }
                  ),
                  [[vPermission, 'team:member:manage']]
                ),
              default: () =>
                `确定将成员「${row.nickname || row.username}」从团队移除吗？其在团队内各项目的角色将一并移除。`,
            }
          )
        );
      }
    }
    return h(NSpace, { size: 4, wrap: false }, { default: () => children });
  };

  const columns: DataTableColumns<TeamMemberVO> = [
    { title: '用户名', key: 'username' },
    { title: '昵称', key: 'nickname' },
    {
      title: '角色',
      key: 'role',
      render(row) {
        const isAdminRole = row.roleCode === 'admin' || row.roleCode === 'team_admin';
        const children: VNodeChild[] = [
          h(
            NTag,
            { type: isAdminRole ? 'error' : 'info', size: 'small' },
            { default: () => row.roleName || '-' }
          ),
        ];
        if (row.superAdmin) {
          children.push(h(NTag, { type: 'error', size: 'small' }, { default: () => '超管' }));
        }
        return h(NSpace, { size: 4, wrap: false }, { default: () => children });
      },
    },
    {
      title: '状态',
      key: 'status',
      width: 100,
      render(row) {
        return renderStatusSwitch(row);
      },
    },
    {
      title: '加入时间',
      key: 'joinTime',
      render(row) {
        return formatDate(row.joinTime);
      },
    },
    {
      title: '操作',
      key: 'operations',
      width: 260,
      render(row) {
        return renderMemberActions(row);
      },
    },
  ];

  // ========== 加载数据 ==========
  const loadRoles = async () => {
    // 普通成员无成员管理权限，跳过角色列表加载，避免触发 403 提示
    if (!canManageMember.value) {
      roleList.value = [];
      return;
    }
    try {
      const res: any = await getRoleList(teamStore.teamId || undefined);
      if (res.code === 200 && res.data) {
        // 用户管理只分配「团队级」身份：仅 普通成员。
        // 团队管理员唯一来源是 team.owner_id（团队设置中变更）；
        // 项目管理员、各类自定义模板都是项目级，需在「项目成员」入口按项目分配。
        const teamLevelCodes = ['team_member', 'member'];
        roleList.value = (res.data as Role[]).filter(
          (r) => r.code != null && teamLevelCodes.includes(r.code)
        );
      }
    } catch (e) {
      console.error(e);
    }
  };

  const loadData = async () => {
    if (!teamStore.teamId) {
      memberList.value = [];
      return;
    }
    const res: any = await track(getTeamMembers(teamStore.teamId));
    if (res?.code === 200 && res.data) {
      memberList.value = res.data;
    } else {
      memberList.value = [];
      if (res) loadError.value = true;
    }
  };

  // ========== 查看详情 ==========
  const currentShowUser = ref<TeamMemberVO | null>(null);
  const showDetailModal = computed({
    get: () => currentShowUser.value != null,
    set: (v: boolean) => {
      if (!v) currentShowUser.value = null;
    },
  });
  const viewUserInfo = (record: TeamMemberVO) => {
    currentShowUser.value = record;
  };

  // ========== 分配角色 ==========
  const roleModalVisible = ref(false);
  const roleForm = reactive({
    userId: undefined as number | undefined,
    username: '',
    roleId: undefined as number | undefined,
  });

  const openRoleModal = (record: TeamMemberVO) => {
    roleForm.userId = record.userId;
    roleForm.username = record.username || '';
    roleForm.roleId = record.roleId;
    roleModalVisible.value = true;
  };

  // 返回 false 阻止弹窗关闭
  const handleRoleSubmit = async () => {
    if (!roleForm.userId || !teamStore.teamId || !roleForm.roleId) {
      Message.warning('缺少参数');
      return false;
    }
    try {
      const res: any = await updateTeamMemberRole({
        teamId: teamStore.teamId,
        userId: roleForm.userId,
        roleId: roleForm.roleId,
      });
      if (res.code === 200) {
        Message.success('角色分配成功');
        await loadData();
        return true;
      }
      Message.error(res.msg || '角色分配失败');
      return false;
    } catch (e) {
      console.error(e);
      Message.error('角色分配失败');
      return false;
    }
  };

  // ========== 移除成员 ==========
  const handleRemove = async (record: TeamMemberVO) => {
    if (!record.userId || !teamStore.teamId) return;
    try {
      const res: any = await removeTeamMember({
        teamId: teamStore.teamId,
        userId: record.userId,
      });
      if (res.code === 200) {
        Message.success('移除成功');
        await loadData();
      } else {
        Message.error(res.msg || '移除失败');
      }
    } catch (e) {
      console.error(e);
      Message.error('移除失败');
    }
  };

  // ========== 状态切换 ==========
  const doUpdateStatus = async (record: TeamMemberVO, val: boolean) => {
    try {
      const res: any = await updateTeamMemberStatus({
        teamId: teamStore.teamId,
        userId: record.userId,
        status: val ? 1 : 0,
      });
      if (res.code === 200) {
        Message.success('状态更新成功');
        await loadData();
      } else {
        Message.error(res.msg || '状态更新失败');
      }
    } catch (e) {
      console.error(e);
      Message.error('状态更新失败');
    }
  };

  const handleStatusChange = async (record: TeamMemberVO, val: boolean) => {
    if (!record.userId || !teamStore.teamId) return;
    // 禁用是高危操作，二次确认；启用低风险直接执行（switch 用受控 value，取消不会残留态）
    if (!val) {
      Modal.confirm({
        title: '禁用成员',
        content: `确定禁用成员「${record.nickname || record.username}」吗？禁用后其将无法在该团队下进行任何操作。`,
        okText: '禁用',
        cancelText: '取消',
        onOk: () => doUpdateStatus(record, val),
      });
      return;
    }
    await doUpdateStatus(record, val);
  };

  // ========== 邀请成员 ==========
  const inviteModalVisible = ref(false);
  const inviteLoading = ref(false);
  const userLoading = ref(false);
  const userOptions = ref<UserVO[]>([]);
  const selectedUserIds = ref<string[]>([]);

  const inviteUserOptions = computed(() =>
    userOptions.value.map((u) => ({
      label: `${u.nickname || u.username}（${u.username}）`,
      value: String(u.id),
    }))
  );

  // 用户下拉全选
  const isAllUsersSelected = computed(
    () => userOptions.value.length > 0 && selectedUserIds.value.length === userOptions.value.length
  );
  const isUserSelectionPartial = computed(
    () => selectedUserIds.value.length > 0 && !isAllUsersSelected.value
  );
  const toggleSelectAllUsers = (checked: boolean) => {
    selectedUserIds.value = checked
      ? userOptions.value.map((u) => String(u.id))
      : [];
  };

  // 角色下拉中的特殊选项：项目管理员（值用负数占位，提交时转换为 assignAsProjectAdmin）
  const PROJECT_ADMIN_OPTION_VALUE = -1;
  const projectList = ref<Project[]>([]);
  const projectRoleList = ref<Role[]>([]);
  const inviteForm = reactive({
    assignProjectRole: false,
    projectId: undefined as number | undefined,
    projectRoleId: undefined as number | undefined,
  });

  const projectSelectOptions = computed(() =>
    projectList.value.map((p) => ({ label: p.projectName, value: p.id as number }))
  );
  const projectRoleSelectOptions = computed(() => [
    {
      label: '项目管理员（将替换现任项目管理员，多选用户时不可选）',
      value: PROJECT_ADMIN_OPTION_VALUE,
      disabled: selectedUserIds.value.length > 1,
    },
    ...projectRoleList.value.map((r) => ({ label: r.name, value: r.id as number })),
  ]);

  // 多选用户时不支持指定项目管理员（owner_id 单人），自动清掉该选择
  watch(
    () => selectedUserIds.value.length,
    (len) => {
      if (len > 1 && inviteForm.projectRoleId === PROJECT_ADMIN_OPTION_VALUE) {
        inviteForm.projectRoleId = undefined;
        Message.info('多选用户时不支持指定项目管理员，已切换为默认角色');
      }
    }
  );

  const loadInviteProjectList = async () => {
    if (!teamStore.teamId) {
      projectList.value = [];
      return;
    }
    try {
      const res: any = await getProjectListByTeamId(String(teamStore.teamId));
      projectList.value = res.code === 200 && res.data ? res.data : [];
    } catch (e) {
      console.error(e);
      projectList.value = [];
    }
  };

  // 切换项目时加载该项目可分配的模板角色（全局模板 + 该项目模板）
  const onInviteProjectChange = async (projectId?: number) => {
    inviteForm.projectRoleId = undefined;
    projectRoleList.value = [];
    if (!projectId) return;
    try {
      const res: any = await getProjectRoleOptions(projectId);
      const all: Role[] = res.code === 200 && res.data ? res.data : [];
      // 项目级可分配角色 = 自定义模板(TEMPLATE)；项目管理员走 owner_id，用特殊选项表示
      projectRoleList.value = all.filter((r) => r.scopeType === 'TEMPLATE');
    } catch (e) {
      console.error(e);
    }
  };

  const openInviteModal = async () => {
    selectedUserIds.value = [];
    inviteForm.assignProjectRole = false;
    inviteForm.projectId = undefined;
    inviteForm.projectRoleId = undefined;
    projectRoleList.value = [];
    inviteModalVisible.value = true;
    if (!teamStore.teamId) return;
    userLoading.value = true;
    loadInviteProjectList();
    try {
      const res: any = await getInviteUserList(teamStore.teamId);
      if (res.code === 200 && res.data) {
        userOptions.value = res.data;
      }
    } catch (e) {
      console.error(e);
    } finally {
      userLoading.value = false;
    }
  };

  const handleInvite = async () => {
    if (!teamStore.teamId || selectedUserIds.value.length === 0) {
      Message.warning('请选择要邀请的用户');
      return;
    }
    if (inviteForm.assignProjectRole) {
      if (!inviteForm.projectId) {
        Message.warning('请选择项目');
        return;
      }
      if (
        inviteForm.projectRoleId === PROJECT_ADMIN_OPTION_VALUE &&
        selectedUserIds.value.length > 1
      ) {
        Message.warning('指定项目管理员时一次只能邀请一个用户');
        return;
      }
    }
    const assignAsProjectAdmin =
      inviteForm.assignProjectRole &&
      inviteForm.projectRoleId === PROJECT_ADMIN_OPTION_VALUE;
    inviteLoading.value = true;
    try {
      const res: any = await addTeamMember({
        teamId: teamStore.teamId,
        userList: selectedUserIds.value,
        assignProjectRole: inviteForm.assignProjectRole,
        projectId: inviteForm.projectId,
        projectRoleId:
          inviteForm.assignProjectRole && !assignAsProjectAdmin
            ? inviteForm.projectRoleId
            : undefined,
        assignAsProjectAdmin,
      });
      if (res.code === 200) {
        Message.success('邀请成功');
        inviteModalVisible.value = false;
        await loadData();
      } else {
        Message.error(res.msg || '邀请失败');
      }
    } catch (e) {
      console.error(e);
      Message.error('邀请失败');
    } finally {
      inviteLoading.value = false;
    }
  };

  // ========== 新建用户（仅超管） ==========
  const createUserModalVisible = ref(false);
  const createUserLoading = ref(false);
  const createUserResult = ref<{ username: string; password: string } | null>(null);
  const createUserForm = reactive({
    username: '',
    nickname: '',
    email: '',
    phone: '',
  });
  const usernameRules = [
    { required: true, message: '请输入用户名', trigger: ['input', 'blur'] },
    { min: 5, message: '用户名至少5个字符', trigger: ['input', 'blur'] },
    { max: 20, message: '用户名最多20个字符', trigger: ['input', 'blur'] },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '用户名只能包含字母、数字和下划线', trigger: ['input', 'blur'] },
  ];

  const openCreateUserModal = () => {
    createUserForm.username = '';
    createUserForm.nickname = '';
    createUserForm.email = '';
    createUserForm.phone = '';
    createUserResult.value = null;
    createUserModalVisible.value = true;
  };

  const handleCreateUser = async () => {
    if (!createUserForm.username) {
      Message.warning('用户名为必填项');
      return;
    }
    if (createUserForm.username.length < 5 || createUserForm.username.length > 20) {
      Message.warning('用户名长度需要5-20位');
      return;
    }
    if (!/^[a-zA-Z0-9_]+$/.test(createUserForm.username)) {
      Message.warning('用户名只能包含字母、数字和下划线');
      return;
    }
    createUserLoading.value = true;
    try {
      const res: any = await adminCreateUser({
        username: createUserForm.username,
        nickname: createUserForm.nickname || undefined,
        email: createUserForm.email || undefined,
        phone: createUserForm.phone || undefined,
      });
      if (res.code === 200 && res.data) {
        createUserResult.value = res.data;
        await loadAllUsers();
      } else {
        Message.error(res.msg || '新建用户失败');
      }
    } catch (e) {
      console.error(e);
      Message.error('新建用户失败');
    } finally {
      createUserLoading.value = false;
    }
  };

  // ========== 重置密码（仅超管） ==========
  const resetPwdModalVisible = ref(false);
  const resetPwdLoading = ref(false);
  const resetPwdTarget = ref<UserVO | null>(null);
  const resetPwdResult = ref<{ username: string; password: string } | null>(null);

  const openResetPwdModal = (record: UserVO) => {
    resetPwdTarget.value = record;
    resetPwdResult.value = null;
    resetPwdModalVisible.value = true;
  };

  const handleResetPwd = async () => {
    if (!resetPwdTarget.value) return;
    resetPwdLoading.value = true;
    try {
      const res: any = await adminResetPwd({
        userId: resetPwdTarget.value.id,
      });
      if (res.code === 200 && res.data) {
        resetPwdResult.value = res.data;
      } else {
        Message.error(res.msg || '重置密码失败');
      }
    } catch (e) {
      console.error(e);
      Message.error('重置密码失败');
    } finally {
      resetPwdLoading.value = false;
    }
  };

  // ========== 启用/禁用用户（仅超管，全部用户视图） ==========
  const handleToggleUserStatus = async (record: UserVO) => {
    if (record.id == null) return;
    const enabling = !(Number(record.status) === 1);
    try {
      const res: any = await updateUserStatus(record.id, enabling ? 1 : 0);
      if (res.code === 200) {
        Message.success(enabling ? '已启用' : '已禁用');
        await loadAllUsers();
      } else {
        Message.error(res.msg || '操作失败');
      }
    } catch (e) {
      console.error(e);
      Message.error('操作失败');
    }
  };

  // ========== 工具函数 ==========
  const formatDate = (date?: string) => {
    if (!date) return '-';
    return dayjs(date).format('YYYY-MM-DD HH:mm');
  };

  const copyText = async (text?: string) => {
    if (!text) return;
    try {
      await navigator.clipboard.writeText(text);
      Message.success('已复制');
    } catch {
      Message.warning('复制失败，请手动复制');
    }
  };

  // 监听团队变化
  watch(
    () => teamStore.teamId,
    async () => {
      currentTeamId.value = teamStore.teamId || undefined;
      await loadCurrentUserRole();
      await loadTeams();
      await loadRoles();
      await loadData();
    },
    { immediate: true }
  );

  onMounted(async () => {
    await loadCurrentUserRole();
    if (props.embeddedInWorkspace) {
      viewMode.value = 'team';
      await loadTeams();
      await loadRoles();
      await loadData();
      return;
    }
    // 超管：用户管理只展示「全部用户」（平台级），团队成员管理已并入「团队管理」
    if (isSuperAdmin.value) {
      viewMode.value = 'all';
      await loadAllUsers();
      return;
    }
    await loadTeams();
    await loadRoles();
    await loadData();
  });
</script>

<style scoped lang="less">
  .user-manager {
    padding: 0 20px 20px;
  }

  .user-manager.embedded {
    padding: 0;
  }

  .page-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 16px;
  }

  .page-title {
    font-size: 18px;
    font-weight: 600;
    color: var(--color-text-1);
  }

  .search-card {
    margin-bottom: 16px;
  }

  .invite-hint {
    margin: 0 0 16px;
    color: var(--color-text-3);
  }

  .pwd-result {
    p {
      margin: 8px 0;
    }
  }

  .pwd-hint {
    color: var(--color-text-3);
    font-size: 12px;
  }
</style>
