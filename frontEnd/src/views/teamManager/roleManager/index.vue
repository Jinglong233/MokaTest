<template>
  <div class="role-manager" :class="{ embedded: embeddedInWorkspace }">
    <!-- 顶部标题 -->
    <div class="page-header">
      <Space v-if="!embeddedInWorkspace">
        <span class="page-title">角色管理</span>
        <Tag v-if="teamStore.teamName" color="blue">{{ teamStore.teamName }}</Tag>
      </Space>
      <span v-else/>
      <Button v-permission="'team:role:manage'" v-if="isSuperAdmin" type="primary" shape="round" @click="openRoleForm()">
        <template #icon>
          <AddOutline class="tm-icon"/>
        </template>
        新建角色
      </Button>
    </div>

    <!-- 角色列表 -->
    <Spin :spinning="loading" class="role-spin">
      <LoadError v-if="loadError" @retry="loadRoles"/>
      <Empty v-else-if="roleList.length === 0" class="role-empty" description="暂无角色数据"/>
      <template v-else>
        <!-- 系统预设角色 -->
        <div class="role-section">
          <div class="role-section-header">
            <span class="role-section-title">系统预设角色</span>
            <span class="role-section-desc">平台内置角色，权限由系统统一维护、随功能升级自动放行，无需也无法逐项配置</span>
          </div>
          <Table
            :columns="systemColumns"
            :data-source="systemRoles"
            :pagination="false"
            :row-key="(row: Role) => row.id ?? ''"
            :scroll="{ x: 760 }"
          />
        </div>

        <!-- 自定义角色 -->
        <div class="role-section">
          <div class="role-section-header">
            <span class="role-section-title">自定义角色</span>
            <span class="role-section-desc">按团队需要创建，可逐项配置权限、编辑信息或删除</span>
          </div>
          <Table
            :columns="customColumns"
            :data-source="customRoles"
            :pagination="false"
            :row-key="(row: Role) => row.id ?? ''"
            :scroll="{ x: 790 }"
          />
        </div>
      </template>
    </Spin>

    <!-- 角色表单弹窗 -->
    <Modal
      :open="roleFormVisible"
      :title="editingRole.id ? '编辑角色' : '新建角色'"
      :confirm-loading="roleFormSubmitting"
      ok-text="确定"
      cancel-text="取消"
      :destroy-on-hidden="true"
      @ok="handleRoleFormSubmit"
      @cancel="roleFormVisible = false"
    >
      <Form
        ref="roleFormRef"
        :model="editingRole"
        :rules="roleRules"
        :label-col="{ span: 5 }"
        :wrapper-col="{ span: 19 }"
      >
        <FormItem label="角色名称" name="name">
          <Input v-model:value="editingRole.name" placeholder="如：测试负责人"/>
        </FormItem>
        <FormItem label="角色编码" name="code">
          <Input
            v-model:value="editingRole.code"
            placeholder="如：test_leader"
            :disabled="!!editingRole.id"
          />
        </FormItem>
        <FormItem label="角色说明" name="description">
          <TextArea v-model:value="editingRole.description" placeholder="请输入角色说明" :rows="3"/>
        </FormItem>
      </Form>
    </Modal>

    <!-- 权限分配抽屉 -->
    <Drawer
      :open="permissionModalVisible"
      :size="900"
      :mask="{ enabled: true, closable: false }"
      :destroy-on-hidden="true"
      root-class="role-permission-drawer"
      :title="`${currentRole?.name} 的${canEditPermissions ? '权限配置' : '权限查看'}`"
      @close="handleDrawerCancel"
    >
      <div class="permission-drawer-body">
        <p v-if="canEditPermissions" class="permission-tip">
          按业务模块归类后勾选对应权限，保存后即时生效
        </p>
        <p v-else-if="!isSystemRoleReadonly" class="permission-tip">
          仅超级管理员可修改角色权限，当前为只读查看
        </p>

        <!-- 系统预设角色：拥有全部权限，无需逐项配置，只展示说明 -->
        <div v-if="isSystemRoleReadonly" class="system-role-desc">
          <div class="system-role-desc-title">{{ systemRoleDescription.title }}</div>
          <p class="system-role-desc-text">{{ systemRoleDescription.desc }}</p>
          <p class="system-role-desc-note">
            说明：系统预设角色拥有对应范围的全部权限，由系统统一维护、随功能升级自动放行，无需也无法逐项配置。
          </p>
        </div>

        <!-- 自定义角色：可编辑权限配置 -->
        <template v-if="!isSystemRoleReadonly">
          <!-- 顶部工具栏：进度 + 搜索 + 全局全选/清空 -->
          <div class="permission-toolbar">
            <div class="toolbar-progress">
              <span class="toolbar-progress-text">已选：<span class="toolbar-progress-checked">{{ checkedVisibleCount }}</span>/{{ totalVisibleCount }}</span>
              <Progress
                class="toolbar-progress-bar"
                :percent="progressPercent"
                :show-info="false"
                size="small"
              />
            </div>
            <div class="toolbar-actions">
              <Input
                v-model:value="searchKeyword"
                placeholder="搜索权限名称"
                allow-clear
                style="width: 220px"
              />
              <Button v-if="canEditPermissions" size="small" @click="handleSelectAll">
                <template #icon>
                  <CheckboxOutline class="tm-icon"/>
                </template>
                全选
              </Button>
              <Button v-if="canEditPermissions" size="small" @click="handleClearAll">
                <template #icon>
                  <BrushOutline class="tm-icon"/>
                </template>
                清空
              </Button>
            </div>
          </div>

          <div class="permission-layout">
            <!-- 左侧模块导航 -->
            <div class="permission-nav" :class="{ dimmed: isSearching }">
              <div class="permission-nav-list">
                <div
                  v-for="domain in visibleGroupedPermissions"
                  :key="domain.key"
                  class="permission-nav-item"
                  :class="{ active: selectedDomainKey === domain.key }"
                  role="button"
                  tabindex="0"
                  @click="selectedDomainKey = domain.key"
                  @keydown.enter="selectedDomainKey = domain.key"
                >
                  <div class="nav-item-main">
                    <span class="nav-title">{{ domain.title }}</span>
                  </div>
                  <span class="nav-count">
                    {{ getDomainCheckedCount(domain) }}/{{ getDomainTotalCount(domain) }}
                  </span>
                </div>
              </div>
            </div>

            <!-- 右侧权限内容 -->
            <div class="permission-content">
              <div v-if="isSearching && !hasFilteredModules" class="permission-empty">
                <Empty description="未找到匹配的权限"/>
              </div>

              <div class="permission-domain">
                <template v-for="group in filteredGroups" :key="group.domainKey">
                  <div v-if="isSearching" class="permission-domain-title">
                    <span>{{ group.domainTitle }}</span>
                  </div>
                  <div
                    v-for="module in group.modules"
                    :key="module.key"
                    class="permission-module-card"
                  >
                    <div class="module-card-header">
                      <div class="module-card-title" @click="toggleModuleAll(module)">
                        <Checkbox
                          :checked="getModuleIndeterminateState(module)"
                          :indeterminate="getModuleIndeterminate(module)"
                          :disabled="!canEditPermissions"
                          @click.stop
                          @change="() => toggleModuleAll(module)"
                        >
                          <span>{{ module.title }}</span>
                        </Checkbox>
                        <span class="module-card-count" @click.stop>
                          {{ getModuleCheckedCount(module) }}/{{ module.permissions.length }}
                        </span>
                      </div>
                      <Button v-if="canEditPermissions" type="text" size="small" @click="toggleModuleAll(module)">
                        {{ getModuleCheckedCount(module) === module.permissions.length ? '取消全选' : '全选' }}
                      </Button>
                    </div>
                    <div class="permission-checkbox-group">
                      <Checkbox
                        v-for="p in module.permissions"
                        :key="p.id"
                        :checked="checkedPermissionKeys.includes(p.id as number)"
                        :disabled="!canEditPermissions"
                        @change="(e) => handlePermissionToggle(module, p, e.target.checked)"
                      >
                        {{ p.name }}
                      </Checkbox>
                    </div>
                  </div>
                </template>
              </div>
            </div>
          </div>
        </template>
      </div>
      <template #footer>
        <div class="drawer-footer">
          <span v-if="!isSystemRoleReadonly && changeCount > 0" class="change-count">
            已改动 {{ changeCount }} 项
          </span>
          <Space>
            <Button @click="handleDrawerCancel">{{ canEditPermissions ? '取消' : '关闭' }}</Button>
            <Button
              v-if="canEditPermissions"
              type="primary"
              :loading="savingPermission"
              :disabled="changeCount === 0"
              @click="handlePermissionSave"
            >保存</Button>
          </Space>
        </div>
      </template>
    </Drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, h, reactive, ref, resolveDirective, watch, withDirectives } from 'vue';
import type { Component, VNodeChild } from 'vue';
import {
  App,
  Button,
  Checkbox,
  Drawer,
  Dropdown,
  Empty,
  Form,
  FormItem,
  Input,
  Modal,
  Progress,
  Space,
  Spin,
  Table,
  Tag,
  TextArea,
  Tooltip,
} from 'antdv-next';
import type { FormInstance, Rule, TableColumnsType } from 'antdv-next';
import {
  AddOutline,
  BrushOutline,
  CheckboxOutline,
  CreateOutline,
  EllipsisHorizontalOutline,
  EyeOutline,
  InformationCircleOutline,
  LockClosedOutline,
  PersonOutline,
  TrashOutline,
} from '@vicons/ionicons5';
import useTeamStore from '@/store/modules/team';
import { usePermissionStore } from '@/store/modules/permission';
import { useUserStore } from '@/store';
import useLoadState from '@/hooks/useLoadState';
import LoadError from '@/components/load-error/index.vue';
import { Role } from '@/types/domain/Role';
import { Permission } from '@/types/domain/Permission';
import { TeamMemberVO } from '@/types/vo/TeamMemberVO';
import {
  getRoleList,
  createRole,
  updateRole,
  deleteRole,
  getPermissionTree,
  getRolePermissions,
  assignRolePermissions,
} from '@/api/MyApi/rbac';
import { getTeamMembers } from '@/api/MyApi/team';
import { getUserInfo } from '@/api/MyApi/user';

const vPermission = resolveDirective('permission');
const { message, modal } = App.useApp();

const teamStore = useTeamStore();
const permissionStore = usePermissionStore();
const userStore = useUserStore();

const props = defineProps<{ embeddedInWorkspace?: boolean }>();

const memberList = ref<TeamMemberVO[]>([]);

// 当前登录用户角色，直接从接口获取，避免 Pinia 缓存导致判断错误
const currentUserRole = ref<string>('');
const isSuperAdmin = computed(() => currentUserRole.value === 'super_admin');

const loadCurrentUserRole = async () => {
  try {
    const res: any = await getUserInfo();
    if (res.code === 200 && res.data) {
      currentUserRole.value = res.data.role || '';
      userStore.setInfo(res.data);
    }
  } catch (e) {
    console.error('加载当前用户信息失败', e);
  }
};

interface GroupedPermissionModule {
  key: string;
  title: string;
  permissions: Permission[];
}

interface GroupedPermissionDomain {
  key: string;
  title: string;
  modules: GroupedPermissionModule[];
}

const domainNames: Record<string, string> = {
  team: '团队管理',
  project: '项目管理',
  qa: '质量管理',
  auto: '自动化测试',
  report: '测试报告',
  knowledge: '知识库',
};

const domainOrder = ['team', 'project', 'qa', 'auto', 'report', 'knowledge'];

const moduleMapping: Record<string, { domain: string; module: string }> = {
  'team:member': { domain: 'team', module: '团队成员' },
  'team:role': { domain: 'team', module: '团队角色' },
  project: { domain: 'project', module: '项目管理' },
  'qa:requirement': { domain: 'qa', module: '需求管理' },
  'qa:bug:comment': { domain: 'qa', module: 'BUG评论' },
  'qa:bug:operationlog': { domain: 'qa', module: 'BUG操作日志' },
  'qa:bug': { domain: 'qa', module: 'BUG管理' },
  'qa:testcase': { domain: 'qa', module: '用例管理' },
  'qa:review': { domain: 'qa', module: '用例评审' },
  'qa:testplan': { domain: 'qa', module: '测试计划' },
  'qa:module': { domain: 'qa', module: '模块管理' },
  'qa:overview': { domain: 'qa', module: '质量概览' },
  'qa:ai': { domain: 'qa', module: 'AI 功能' },
  'auto:scene': { domain: 'auto', module: 'UI场景' },
  'auto:api': { domain: 'auto', module: 'API接口' },
  'auto:plan:webhook': { domain: 'auto', module: 'Webhook' },
  'auto:plan': { domain: 'auto', module: '自动化任务' },
  'auto:element': { domain: 'auto', module: '元素库' },
  'auto:env': { domain: 'auto', module: '环境管理' },
  'auto:globalvar': { domain: 'auto', module: '全局变量' },
  'auto:step': { domain: 'auto', module: '测试步骤' },
  'auto:overview': { domain: 'auto', module: '自动化概览' },
  'auto:template': { domain: 'auto', module: '数据模板' },
  'auto:function': { domain: 'auto', module: '自定义函数' },
  report: { domain: 'report', module: '测试报告' },
  knowledge: { domain: 'knowledge', module: '知识库' },
};

const findModuleMapping = (code?: string) => {
  if (!code) return null;
  const entries = Object.entries(moduleMapping).sort(
    (a, b) => b[0].length - a[0].length
  );
  for (const [prefix, value] of entries) {
    if (code === prefix || code.startsWith(`${prefix}:`)) {
      return {
        domain: value.domain,
        moduleKey: prefix,
        moduleTitle: value.module,
      };
    }
  }
  return null;
};

const groupedPermissions = computed(() => {
  const groups: Record<
    string,
    { title: string; modules: Record<string, { title: string; permissions: Permission[] }> }
  > = {};

  const traverse = (nodes: Permission[]) => {
    nodes.forEach((node) => {
      const mapping = findModuleMapping(node.code);
      // 只把 BUTTON 类型权限作为可勾选叶子节点，MENU/API 仅用于分组，不显示为勾选框
      if (mapping && node.type === 'BUTTON') {
        if (!groups[mapping.domain]) {
          groups[mapping.domain] = { title: domainNames[mapping.domain], modules: {} };
        }
        if (!groups[mapping.domain].modules[mapping.moduleKey]) {
          groups[mapping.domain].modules[mapping.moduleKey] = {
            title: mapping.moduleTitle,
            permissions: [],
          };
        }
        groups[mapping.domain].modules[mapping.moduleKey].permissions.push(node);
      }
      if (node.children?.length) {
        traverse(node.children);
      }
    });
  };

  traverse(permissionTree.value);

  return Object.entries(groups)
    .map(([key, group]) => ({
      key,
      title: group.title,
      modules: Object.entries(group.modules)
        .map(([mKey, m]) => ({
          key: mKey,
          title: m.title,
          permissions: m.permissions.sort((a, b) => (a.sort || 0) - (b.sort || 0)),
        }))
        .sort((a, b) => (a.permissions[0]?.sort || 0) - (b.permissions[0]?.sort || 0)),
    }))
    .sort((a, b) => domainOrder.indexOf(a.key) - domainOrder.indexOf(b.key));
});

// 系统预设角色权限由系统硬编码，权限抽屉只读、不可编辑保存
const isSystemRoleReadonly = computed(() => currentRole.value?.isSystem === 1);

// 角色写操作（新建/编辑/删除/分配权限）后端仅超级管理员可用，其余账号只读查看
const canEditPermissions = computed(
  () => isSuperAdmin.value && !isSystemRoleReadonly.value
);

// 系统预设角色的固定权限说明（拥有全部权限，只展示说明，不展示勾选网格）
const systemRoleDescription = computed(() => {
  const code = currentRole.value?.code;
  if (code === 'team_admin' || code === 'admin') {
    return {
      title: '团队管理员',
      desc: '拥有本团队的全部权限：团队成员与角色管理，以及团队内所有项目的全部操作。',
    };
  }
  if (code === 'project_admin') {
    return {
      title: '项目管理员',
      desc: '项目管理员身份由 project.owner_id 决定（项目设置中变更），拥有该项目全部权限。此角色仅用于成员列表展示。',
    };
  }
  if (code === 'project_member') {
    return {
      title: '项目成员',
      desc: '内置只读成员：全项目查看权限（需求/BUG/用例/场景/报告等只读）。邀请成员时的默认角色，可随时调整为其他权限模板。',
    };
  }
  if (code === 'team_member' || code === 'tester' || code === 'member') {
    return {
      title: '普通成员（团队门票）',
      desc: '本身不含任何业务权限，仅表示用户已加入团队。具体能在某个项目做什么，由该项目分配给他的「项目角色模板」决定。',
    };
  }
  return {
    title: currentRole.value?.name || '系统预设角色',
    desc: '该角色拥有对应范围的全部权限，由系统统一维护。',
  };
});

// 自定义模板可见的权限分组：过滤掉 platform 平台级、整个团队管理域、以及项目域中的成员管理权限
// 模板只含执行类权限：项目域仅保留「项目查看」，项目创建/编辑/删除、成员管理均属管理类，不进模板
const customVisibleGroups = computed(() =>
  groupedPermissions.value
    .filter((domain) => domain.key !== 'team')
    .map((domain) => ({
      ...domain,
      modules: domain.modules
        .map((module) => ({
          ...module,
          permissions: module.permissions.filter((p) => {
            if (p.code?.startsWith('platform:')) return false;
            if (p.code?.startsWith('project:') && p.code !== 'project:view') return false;
            return true;
          }),
        }))
        .filter((module) => module.permissions.length > 0),
    }))
    .filter((domain) => domain.modules.length > 0)
);

const visibleGroupedPermissions = computed(() =>
  // 系统角色展示全部权限；自定义模板只展示可配置的执行类权限
  currentRole.value?.isSystem === 1 ? groupedPermissions.value : customVisibleGroups.value
);

const selectedDomainKey = ref<string>('');

// ========== 权限范围列：各角色已配置权限数 ==========
// roleId -> 已分配的权限ID列表（列表加载后批量拉取）
const rolePermissionMap = ref<Record<number, number[]>>({});

// 自定义角色可配置的权限ID集合与总数（与抽屉可见范围口径一致）
const customVisibleIds = computed(() => {
  const ids = new Set<number>();
  customVisibleGroups.value.forEach((domain) => {
    domain.modules.forEach((m) => {
      m.permissions.forEach((p) => {
        if (p.id) ids.add(p.id as number);
      });
    });
  });
  return ids;
});
const customVisibleCount = computed(() => customVisibleIds.value.size);

const getCustomPermCount = (role: Role) => {
  const ids = rolePermissionMap.value[role.id as number];
  if (!ids) return '…';
  return ids.filter((id) => customVisibleIds.value.has(id)).length;
};

const loadAllRolePermissions = async () => {
  const entries = await Promise.all(
    roleList.value.map(async (r) => {
      try {
        const res: any = await getRolePermissions(r.id as number);
        const ids = res.code === 200 && res.data ? res.data.map((id: any) => Number(id)) : [];
        return [r.id as number, ids] as [number, number[]];
      } catch (e) {
        return [r.id as number, []] as [number, number[]];
      }
    })
  );
  rolePermissionMap.value = Object.fromEntries(entries);
};

const getDomainCheckedCount = (domain: GroupedPermissionDomain) =>
  domain.modules.reduce(
    (sum, m) => sum + m.permissions.filter((p) => checkedPermissionKeys.value.includes(p.id as number)).length,
    0
  );

const getDomainTotalCount = (domain: GroupedPermissionDomain) =>
  domain.modules.reduce((sum, m) => sum + m.permissions.length, 0);

const getModuleCheckedCount = (module: GroupedPermissionModule) => {
  return module.permissions.filter((p) =>
    checkedPermissionKeys.value.includes(p.id as number)
  ).length;
};

const getModuleCheckedKeys = (module: GroupedPermissionModule) => {
  return module.permissions
    .filter((p) => checkedPermissionKeys.value.includes(p.id as number))
    .map((p) => p.id as number);
};

const getModuleIndeterminateState = (module: GroupedPermissionModule) => {
  const checked = getModuleCheckedCount(module);
  return checked === module.permissions.length && checked > 0;
};

const getModuleIndeterminate = (module: GroupedPermissionModule) => {
  const checked = getModuleCheckedCount(module);
  return checked > 0 && checked < module.permissions.length;
};

// ========== 搜索 ==========
const searchKeyword = ref('');
const isSearching = computed(() => searchKeyword.value.trim().length > 0);

// 非搜索态：只展示当前选中域；搜索态：跨全部业务域按权限名过滤，结果按域分组
const filteredGroups = computed(() => {
  if (!isSearching.value) {
    const domain = visibleGroupedPermissions.value.find((d) => d.key === selectedDomainKey.value);
    return domain
      ? [{ domainKey: domain.key, domainTitle: domain.title, modules: domain.modules }]
      : [];
  }
  const kw = searchKeyword.value.trim().toLowerCase();
  return visibleGroupedPermissions.value
    .map((domain) => ({
      domainKey: domain.key,
      domainTitle: domain.title,
      modules: domain.modules
        .map((module) => ({
          ...module,
          permissions: module.permissions.filter((p) => p.name?.toLowerCase().includes(kw)),
        }))
        .filter((module) => module.permissions.length > 0),
    }))
    .filter((group) => group.modules.length > 0);
});

const hasFilteredModules = computed(() =>
  filteredGroups.value.some((group) => group.modules.length > 0)
);

// ========== 依赖联动：view-update / view-delete / view-create 关系 ==========
// 规则：取消 view 时，同资源的 update/delete/create 被连带取消；
// 反向勾选 update/delete/create 时，自动补齐 view。
const viewDependencyMap = computed(() => {
  const map: Record<string, string[]> = {};
  const collect = (nodes: Permission[]) => {
    nodes.forEach((node) => {
      if (node.code && node.type === 'BUTTON') {
        const parts = node.code.split(':');
        const action = parts[parts.length - 1];
        const resource = parts.slice(0, -1).join(':');
        if (action && resource) {
          const viewCode = `${resource}:view`;
          if (node.code !== viewCode) {
            if (!map[viewCode]) map[viewCode] = [];
            if (!map[viewCode].includes(node.code)) map[viewCode].push(node.code);
          }
        }
      }
      if (node.children?.length) collect(node.children);
    });
  };
  collect(permissionTree.value);
  return map;
});

const applyDependencyChanges = (
  nextIds: Set<number>,
  prevIds: number[],
  permissionMap: Map<number, Permission>
) => {
  const codesOf = (ids: number[]) => {
    const codes = new Set<string>();
    ids.forEach((id) => {
      const p = permissionMap.get(id);
      if (p?.code) codes.add(p.code);
    });
    return codes;
  };
  const prevCodes = codesOf(prevIds);
  const nextCodes = codesOf(Array.from(nextIds));

  // 反向补齐：本次新勾选了 update/delete/create，但没有 view，则自动补齐 view
  Object.entries(viewDependencyMap.value).forEach(([viewCode, childCodes]) => {
    const newlyChecked = childCodes.some((c) => nextCodes.has(c) && !prevCodes.has(c));
    if (newlyChecked) {
      const viewPermission = Array.from(permissionMap.values()).find((p) => p.code === viewCode);
      if (viewPermission?.id) nextIds.add(viewPermission.id as number);
    }
  });

  // 连带取消：本次取消了 view，则取消所有关联的 update/delete/create
  Object.entries(viewDependencyMap.value).forEach(([viewCode, childCodes]) => {
    if (prevCodes.has(viewCode) && !nextCodes.has(viewCode)) {
      childCodes.forEach((childCode) => {
        const childPermission = Array.from(permissionMap.values()).find((p) => p.code === childCode);
        if (childPermission?.id) nextIds.delete(childPermission.id as number);
      });
    }
  });
};

const allPermissionMap = computed(() => {
  const map = new Map<number, Permission>();
  const traverse = (nodes: Permission[]) => {
    nodes.forEach((node) => {
      if (node.id) map.set(node.id, node);
      if (node.children?.length) traverse(node.children);
    });
  };
  traverse(permissionTree.value);
  return map;
});

const handleModulePermissionChange = (
  module: GroupedPermissionModule,
  checkedIds: number[]
) => {
  const moduleIds = new Set(module.permissions.map((p) => p.id as number));
  const nextIds = new Set([
    ...checkedPermissionKeys.value.filter((id) => !moduleIds.has(id)),
    ...checkedIds,
  ]);
  applyDependencyChanges(nextIds, checkedPermissionKeys.value, allPermissionMap.value);
  checkedPermissionKeys.value = Array.from(nextIds);
};

const handlePermissionToggle = (
  module: GroupedPermissionModule,
  permission: Permission,
  checked: boolean
) => {
  const next = new Set(getModuleCheckedKeys(module));
  const id = permission.id as number;
  if (checked) next.add(id);
  else next.delete(id);
  handleModulePermissionChange(module, Array.from(next));
};

const toggleModuleAll = (module: GroupedPermissionModule) => {
  const moduleIds = module.permissions.map((p) => p.id as number);
  const allChecked = moduleIds.every((id) => checkedPermissionKeys.value.includes(id));
  let nextIds: Set<number>;
  if (allChecked) {
    nextIds = new Set(checkedPermissionKeys.value.filter((id) => !moduleIds.includes(id)));
  } else {
    nextIds = new Set(checkedPermissionKeys.value);
    moduleIds.forEach((id) => nextIds.add(id));
  }
  applyDependencyChanges(nextIds, checkedPermissionKeys.value, allPermissionMap.value);
  checkedPermissionKeys.value = Array.from(nextIds);
};

// ========== 全局全选/清空 + 勾选进度 ==========
// 可见权限 ID 集合：进度与全选只针对页面上实际展示的权限，
// 已选中的隐藏权限（如平台级、MENU/API 节点）不参与计数
const visiblePermissionIds = computed(() => {
  const ids = new Set<number>();
  visibleGroupedPermissions.value.forEach((domain) => {
    domain.modules.forEach((m) => {
      m.permissions.forEach((p) => {
        if (p.id) ids.add(p.id as number);
      });
    });
  });
  return ids;
});

const totalVisibleCount = computed(() => visiblePermissionIds.value.size);

const checkedVisibleCount = computed(
  () => checkedPermissionKeys.value.filter((id) => visiblePermissionIds.value.has(id)).length
);

const handleSelectAll = () => {
  // 只做全选：补齐所有可见权限，保留隐藏权限的既有选中状态
  const next = new Set(checkedPermissionKeys.value);
  visiblePermissionIds.value.forEach((id) => next.add(id));
  checkedPermissionKeys.value = Array.from(next);
};

const handleClearAll = () => {
  checkedPermissionKeys.value = [];
};

const progressPercent = computed(() => {
  if (totalVisibleCount.value === 0) return 0;
  return (checkedVisibleCount.value / totalVisibleCount.value) * 100;
});

// ========== 变更计数 ==========
const originalPermissionKeys = ref<number[]>([]);
const changeCount = computed(() => {
  const original = new Set(originalPermissionKeys.value);
  const current = new Set(checkedPermissionKeys.value);
  let count = 0;
  current.forEach((id) => {
    if (!original.has(id)) count += 1;
  });
  original.forEach((id) => {
    if (!current.has(id)) count += 1;
  });
  return count;
});

// ========== 未保存改动关闭拦截 ==========
const handleDrawerCancel = () => {
  if (!canEditPermissions.value || changeCount.value === 0) {
    permissionModalVisible.value = false;
    return;
  }
  modal.confirm({
    title: '未保存的改动',
    content: '当前权限有未保存的改动，关闭后修改将丢失，是否继续关闭？',
    okText: '继续关闭',
    cancelText: '取消',
    onOk: () => {
      permissionModalVisible.value = false;
    },
  });
};

// ========== 角色列表 ==========
const { loading, loadError, track } = useLoadState();
const roleList = ref<Role[]>([]);

const systemRoles = computed(() => roleList.value.filter((r) => r.isSystem === 1));
const customRoles = computed(() => roleList.value.filter((r) => r.isSystem !== 1));

const loadRoles = async () => {
  // 超管在平台级页面拉取全部角色（系统角色 + 所有团队模板）；
  // 团队管理员只拉取本团队可见范围（系统角色 + 全局模板 + 本团队模板）
  const scopeTeamId = isSuperAdmin.value ? undefined : teamStore.teamId ?? undefined;
  if (!isSuperAdmin.value && !scopeTeamId) {
    roleList.value = [];
    return;
  }
  const res: any = await track(getRoleList(scopeTeamId));
  if (res?.code === 200 && res.data) {
    roleList.value = res.data;
    loadAllRolePermissions();
  } else if (res) {
    loadError.value = true;
  }
};

const loadMembers = async () => {
  if (!teamStore.teamId) {
    memberList.value = [];
    return;
  }
  try {
    const res: any = await getTeamMembers(teamStore.teamId);
    if (res.code === 200 && res.data) {
      memberList.value = res.data;
    }
  } catch (e) {
    console.error(e);
  }
};

const getMemberCount = (roleId?: number) => {
  if (!roleId) return 0;
  return memberList.value.filter((m) => m.roleId === roleId).length;
};

const getRoleIconStyle = (code?: string) => {
  const colorMap: Record<string, { bg: string; color: string }> = {
    admin: { bg: '#fce8ec', color: '#d03050' },
    test_leader: { bg: '#fdf3e3', color: '#f0a020' },
    tester: { bg: '#e8f7ef', color: '#18a058' },
    developer: { bg: '#e8f3fd', color: '#2080f0' },
    readonly: { bg: '#f2f3f5', color: '#86909c' },
  };
  const style = colorMap[code || ''] || { bg: '#f2f3f5', color: '#86909c' };
  return {
    background: style.bg,
    color: style.color,
  };
};

const iconVNode = (icon: Component, style: Record<string, string> = {}) =>
  h(icon, { style: { width: '1em', height: '1em', ...style } });

// 表格单元格渲染（样式类挂在全局 style 块：渲染函数元素不带 scoped 属性）
const renderRoleCell = (row: Role, tagColor: string, tagText: string): VNodeChild =>
  h('div', { class: 'rm-role-cell' }, [
    h('div', { class: 'rm-role-icon', style: getRoleIconStyle(row.code) }, [
      iconVNode(PersonOutline),
    ]),
    h('div', { class: 'rm-role-cell-main' }, [
      h('div', { class: 'rm-role-cell-name' }, [
        h('span', { class: 'rm-role-name-text', title: row.name }, row.name),
        h(Tag, { color: tagColor }, { default: () => tagText }),
      ]),
      h('div', { class: 'rm-role-cell-desc', title: row.description }, row.description || '暂无说明'),
    ]),
  ]);

const roleDropdownMenu = (row: Role) => ({
  items: [
    { key: 'edit', label: '编辑信息', icon: iconVNode(CreateOutline) },
    { key: 'delete', label: '删除角色', danger: true, icon: iconVNode(TrashOutline) },
  ],
  onClick: ({ key }: { key: string | number }) => handleRoleDropdownSelect(String(key), row),
});

const handleRoleDropdownSelect = (key: string, row: Role) => {
  if (key === 'edit') {
    openRoleForm(row);
  } else if (key === 'delete') {
    confirmDeleteRole(row);
  }
};

const roleCodeCell = (row: Role): VNodeChild =>
  h('span', { class: 'rm-role-code', title: row.code }, row.code);

const systemColumns: TableColumnsType<Role> = [
  {
    title: '角色',
    key: 'name',
    width: 270,
    render(_, row) {
      return renderRoleCell(row, 'blue', '系统预设');
    },
  },
  {
    title: '权限范围',
    key: 'scope',
    width: 150,
    render() {
      return h('span', null, [
        '拥有对应范围的全部权限',
        h(
          Tooltip,
          {
            title: '由平台统一维护，权限随功能升级自动放行，无需也无法逐项配置，因此不支持编辑/删除。',
          },
          {
            default: () =>
              h(
                'span',
                {
                  style:
                    'margin-left: 4px; display: inline-flex; vertical-align: -2px; cursor: help; color: var(--color-text-3);',
                },
                [iconVNode(InformationCircleOutline)]
              ),
          }
        ),
      ]);
    },
  },
  {
    title: '成员数',
    key: 'memberCount',
    width: 80,
    align: 'center',
    render(_, row) {
      return h('span', { style: 'font-weight: 600' }, String(getMemberCount(row.id)));
    },
  },
  {
    title: '角色码',
    key: 'code',
    width: 140,
    render(_, row) {
      return roleCodeCell(row);
    },
  },
  {
    title: '操作',
    key: 'operations',
    width: 120,
    align: 'center',
    fixed: 'right',
    render(_, row) {
      if (!permissionStore.hasPermission('team:role:manage')) return '-';
      return withDirectives(
        h(
          Button,
          { size: 'small', type: 'text', onClick: () => openPermissionModal(row) },
          {
            icon: () => iconVNode(EyeOutline),
            default: () => '查看权限',
          }
        ),
        [[vPermission, 'team:role:manage']]
      );
    },
  },
];

const customColumns: TableColumnsType<Role> = [
  {
    title: '角色',
    key: 'name',
    width: 270,
    render(_, row) {
      return renderRoleCell(row, 'green', '自定义');
    },
  },
  {
    title: '权限范围',
    key: 'scope',
    width: 150,
    render(_, row) {
      return `已配置 ${getCustomPermCount(row)} / ${customVisibleCount.value} 项权限`;
    },
  },
  {
    title: '成员数',
    key: 'memberCount',
    width: 80,
    align: 'center',
    render(_, row) {
      return h('span', { style: 'font-weight: 600' }, String(getMemberCount(row.id)));
    },
  },
  {
    title: '角色码',
    key: 'code',
    width: 140,
    render(_, row) {
      return roleCodeCell(row);
    },
  },
  {
    title: '操作',
    key: 'operations',
    width: 150,
    align: 'center',
    fixed: 'right',
    render(_, row) {
      if (!permissionStore.hasPermission('team:role:manage')) return '-';
      const actions: VNodeChild[] = [
        withDirectives(
          h(
            Button,
            { size: 'small', type: 'text', onClick: () => openPermissionModal(row) },
            {
              icon: () => iconVNode(isSuperAdmin.value ? LockClosedOutline : EyeOutline),
              default: () => (isSuperAdmin.value ? '配置权限' : '查看权限'),
            }
          ),
          [[vPermission, 'team:role:manage']]
        ),
      ];
      if (isSuperAdmin.value) {
        actions.push(
          withDirectives(
            h(
              Dropdown,
              { trigger: ['click'], menu: roleDropdownMenu(row) },
              {
                default: () =>
                  h(
                    Button,
                    { size: 'small', type: 'text' },
                    { icon: () => iconVNode(EllipsisHorizontalOutline) }
                  ),
              }
            ),
            [[vPermission, 'team:role:manage']]
          )
        );
      }
      return h(Space, { size: 4 }, { default: () => actions });
    },
  },
];

// ========== 角色表单 ==========
const roleFormVisible = ref(false);
const roleFormSubmitting = ref(false);
const roleFormRef = ref<FormInstance | null>(null);
const editingRole = reactive<Role>({});

const roleRules: Record<string, Rule[]> = {
  name: [{ required: true, message: '请输入角色名称', trigger: ['change', 'blur'] }],
  code: [{ required: true, message: '请输入角色编码', trigger: ['change', 'blur'] }],
};

const openRoleForm = (role?: Role) => {
  // 只回填可编辑字段，避免把 teamId / isSystem 等不可变字段带进请求
  Object.assign(editingRole, {
    id: role?.id,
    name: role?.name || '',
    code: role?.code || '',
    description: role?.description || '',
  });
  roleFormVisible.value = true;
};

const handleRoleFormSubmit = async () => {
  try {
    await roleFormRef.value?.validate();
  } catch {
    return;
  }
  roleFormSubmitting.value = true;
  try {
    const editable = {
      name: editingRole.name,
      code: editingRole.code,
      description: editingRole.description || '',
    };
    // 更新只提交白名单字段；teamId / scopeType / scopeId / isSystem 后端无校验，绝不能回传
    const res: any = editingRole.id
      ? await updateRole({ id: editingRole.id, ...editable })
      : await createRole({
          ...editable,
          teamId: teamStore.teamId ?? undefined,
        });
    if (res.code === 200) {
      message.success(editingRole.id ? '更新成功' : '创建成功');
      roleFormVisible.value = false;
      await loadRoles();
    }
  } catch (e) {
    // 业务失败 msg 已由响应拦截器统一提示
    console.error(e);
  } finally {
    roleFormSubmitting.value = false;
  }
};

const confirmDeleteRole = (role: Role) => {
  modal.confirm({
    title: '删除角色',
    // 后端只拦截团队成员引用，项目成员的模板授权不检查，删除后会静默失效
    content: '删除后该角色的权限配置会被清空，正在使用该模板的项目成员将失去对应权限（无额外提示），确定删除吗？',
    okText: '删除',
    cancelText: '取消',
    okButtonProps: { danger: true },
    onOk: () => handleDeleteRole(role.id),
  });
};

const handleDeleteRole = async (id?: number) => {
  if (!id) return;
  try {
    const res: any = await deleteRole(id);
    if (res.code === 200) {
      message.success('删除成功');
      await loadRoles();
    }
  } catch (e) {
    // 业务失败 msg 已由响应拦截器统一提示
    console.error(e);
  }
};

// ========== 权限分配 ==========
const permissionModalVisible = ref(false);
const currentRole = ref<Role | null>(null);
const permissionTree = ref<Permission[]>([]);
const checkedPermissionKeys = ref<number[]>([]);
const savingPermission = ref(false);

const loadPermissionTree = async () => {
  try {
    const res: any = await getPermissionTree();
    if (res.code === 200 && res.data) {
      permissionTree.value = res.data;
    }
  } catch (e) {
    console.error(e);
  }
};

const openPermissionModal = async (role: Role) => {
  currentRole.value = role;
  checkedPermissionKeys.value = [];
  originalPermissionKeys.value = [];
  searchKeyword.value = '';
  permissionModalVisible.value = true;
  try {
    const res: any = await getRolePermissions(role.id as number);
    if (res.code === 200 && res.data) {
      const keys = res.data.map((id: any) => Number(id));
      checkedPermissionKeys.value = keys;
      originalPermissionKeys.value = [...keys];
    }
  } catch (e) {
    console.error(e);
  }
  // 默认选中第一个业务域
  if (visibleGroupedPermissions.value.length > 0) {
    selectedDomainKey.value = visibleGroupedPermissions.value[0].key;
  }
};

const handlePermissionSave = async () => {
  if (!currentRole.value?.id || !canEditPermissions.value) {
    return;
  }
  savingPermission.value = true;
  try {
    const res: any = await assignRolePermissions(
      currentRole.value.id,
      checkedPermissionKeys.value
    );
    if (res.code === 200) {
      message.success('权限分配成功');
      // 同步列表页「权限范围」计数
      rolePermissionMap.value = {
        ...rolePermissionMap.value,
        [currentRole.value.id]: [...checkedPermissionKeys.value],
      };
      // 分配后当前用户权限实时变化，重新拉取权限编码（相当于刷新 permission store 缓存）
      permissionStore.clearPermissions();
      if (teamStore.teamId) {
        await permissionStore.loadPermissions(teamStore.teamId);
      }
      originalPermissionKeys.value = [...checkedPermissionKeys.value];
      permissionModalVisible.value = false;
    }
  } catch (e) {
    // 业务失败 msg 已由响应拦截器统一提示
    console.error(e);
  } finally {
    savingPermission.value = false;
  }
};

// ========== 监听团队变化 ==========
watch(
  () => teamStore.teamId,
  async () => {
    await loadCurrentUserRole();
    await loadPermissionTree();
    await loadMembers();
    await loadRoles();
  },
  { immediate: true }
);
</script>

<style lang="less">
/* 表格单元格渲染函数创建的元素不带 scoped 属性，样式挂全局（rm- 前缀防串页） */
.rm-role-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.rm-role-icon {
  width: 36px;
  height: 36px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  flex-shrink: 0;
}

.rm-role-cell-main {
  flex: 1;
  min-width: 0;
}

.rm-role-cell-name {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 2px;
}

.rm-role-name-text {
  font-weight: 600;
  color: var(--color-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rm-role-cell-desc {
  font-size: 12px;
  color: var(--color-text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rm-role-code {
  font-size: 12px;
  color: var(--color-text-3);
  font-family: 'Menlo', 'Monaco', monospace;
  background: var(--color-fill-2);
  padding: 2px 8px;
  border-radius: 4px;
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 权限抽屉纵向布局：抽屉体撑满高度，工具栏固定、内容区内部滚动 */
.role-permission-drawer .ant-drawer-body {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
</style>

<style scoped lang="less">
.role-manager {
  padding: 8px 20px 20px;

  &.embedded {
    padding: 0;
  }
}

.tm-icon {
  width: 1em;
  height: 1em;
}

.role-spin {
  width: 100%;

  :deep(.ant-spin-container) {
    width: 100%;
  }
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.page-title {
  font-size: 18px;
  font-weight: 600;
  color: var(--color-text-1);
}

.role-empty {
  margin-top: 80px;
}

.role-section {
  margin-bottom: 24px;
}

.role-section-header {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 12px;
}

.role-section-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--color-text-1);
}

.role-section-desc {
  font-size: 12px;
  color: var(--color-text-3);
}

.system-role-desc {
  padding: 16px;
  background: var(--color-fill-1);
  border-radius: 8px;

  .system-role-desc-title {
    font-size: 15px;
    font-weight: 600;
    color: var(--color-text-1);
    margin-bottom: 8px;
  }

  .system-role-desc-text {
    color: var(--color-text-2);
    line-height: 1.6;
    margin: 0 0 8px;
  }

  .system-role-desc-note {
    color: var(--color-text-3);
    font-size: 12px;
    line-height: 1.6;
    margin: 0;
  }
}

.permission-tip {
  color: var(--color-text-3);
  margin: 0 0 12px;
}

.permission-drawer-body {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.permission-layout {
  display: flex;
  gap: 16px;
  flex: 1;
  min-height: 400px;
}

.permission-nav {
  width: 220px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  border-right: 1px solid var(--color-border-2);
  padding-right: 16px;
  transition: opacity 0.2s ease;

  &.dimmed {
    opacity: 0.45;
  }
}

.permission-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--color-border-2);
}

.toolbar-progress {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: 1;
  min-width: 0;
}

.toolbar-progress-text {
  font-size: 13px;
  color: var(--color-text-2);
  white-space: nowrap;
}

.toolbar-progress-checked {
  color: var(--color-primary-6);
  font-weight: 600;
}

.toolbar-progress-bar {
  flex: 1;
  max-width: 240px;
}

.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.permission-nav-list {
  flex: 1;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.permission-nav-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s ease;

  &:focus-visible {
    outline: 2px solid var(--color-primary-6);
    outline-offset: -2px;
  }

  &:hover {
    background: var(--color-fill-2);
  }

  &.active {
    background: var(--color-primary-light-1);

    .nav-title {
      color: var(--color-primary-6);
      font-weight: 500;
    }
  }
}

.nav-item-main {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.nav-title {
  color: var(--color-text-1);
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.nav-count {
  flex-shrink: 0;
  background: var(--color-fill-2);
  color: var(--color-text-3);
  font-size: 12px;
  line-height: 18px;
  padding: 1px 10px;
  border-radius: 10px;
}

.permission-content {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  overflow-y: auto;
}

.permission-domain {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 8px 4px;
}

.permission-domain-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  font-size: 14px;
  color: var(--color-text-1);
  margin-bottom: -4px;
}

.permission-module-card {
  border-radius: 8px;
  border: 1px solid var(--color-border-2);
  background: var(--color-bg-2);
  overflow: hidden;
}

.module-card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  background: var(--color-fill-1);
  border-bottom: 1px solid var(--color-border-2);
}

.module-card-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 500;
  font-size: 14px;
  cursor: pointer;

  :deep(.ant-checkbox-wrapper) {
    font-weight: 500;
    margin-inline-end: 0;
  }
}

.module-card-count {
  color: var(--color-text-3);
  font-size: 12px;
  font-weight: 400;
  cursor: default;
}

.permission-checkbox-group {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px 24px;
  padding: 12px 16px;

  :deep(.ant-checkbox-wrapper) {
    margin-inline-end: 0;
  }
}

.permission-empty {
  padding: 40px 0;
}

.change-count {
  color: var(--color-text-3);
  font-size: 13px;
}

.drawer-footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
}
</style>
