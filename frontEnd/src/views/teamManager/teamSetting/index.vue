<template>
  <div class="team-setting" :class="{ embedded: embeddedInWorkspace }">
    <div v-if="!embeddedInWorkspace" class="page-header">
      <span class="page-title">团队管理</span>
      <Space>
        <Button
          type="primary"
          @click="openEdit"
        >
          <template #icon><icon-edit /></template>
          编辑团队
        </Button>
        <Button
          v-if="canDissolve"
          danger
          @click="openDissolve"
        >
          <template #icon><icon-delete /></template>
          解散团队
        </Button>
      </Space>
    </div>

    <Spin v-if="loading" size="large" style="display: block; padding-top: 120px; text-align: center" />

    <LoadError v-else-if="loadError" style="margin-top: 80px" @retry="loadCurrentTeam" />

    <template v-else>
      <Empty v-if="!currentTeam" description="请先在顶部选择一个团队" style="margin-top: 120px" />

      <Card v-else class="info-card" :variant="embeddedInWorkspace ? 'borderless' : 'outlined'">
        <Descriptions :column="1" size="large" title="团队信息">
          <DescriptionsItem label="团队名称">
            {{ currentTeam.teamName || '-' }}
            <Tag v-if="currentTeam.isPersonal === 1" color="purple" style="margin-left: 8px">
              个人团队
            </Tag>
          </DescriptionsItem>
          <DescriptionsItem label="状态">
            <Tag :color="currentTeam.status === 1 ? 'green' : 'red'">
              {{ currentTeam.status === 1 ? '正常' : '已禁用' }}
            </Tag>
          </DescriptionsItem>
          <DescriptionsItem label="团队人数">
            {{ currentTeam.teamNumber ?? '-' }}
          </DescriptionsItem>
          <DescriptionsItem label="描述">
            {{ currentTeam.description || '暂无描述' }}
          </DescriptionsItem>
          <DescriptionsItem label="创建时间">
            {{ formatDate(currentTeam.createdAt) }}
          </DescriptionsItem>
        </Descriptions>

        <!-- 嵌入模式：在卡片内展示操作按钮 -->
        <Space v-if="embeddedInWorkspace" style="margin-top: 20px">
          <Button
              type="primary"
            @click="openEdit"
          >
            <template #icon><icon-edit /></template>
            编辑团队
          </Button>
          <Button
            v-if="canDissolve"
            danger
            @click="openDissolve"
          >
            <template #icon><icon-delete /></template>
            解散团队
          </Button>
        </Space>
      </Card>
    </template>

    <!-- 解散团队确认弹窗：高危操作，需输入完整团队名称确认 -->
    <Modal
      v-model:open="dissolveVisible"
      title="解散团队"
      :mask-closable="false"
      :confirm-loading="dissolving"
      :ok-button-props="{
        danger: true,
        disabled: dissolveConfirmText !== currentTeam?.teamName,
      }"
      ok-text="确认解散"
      cancel-text="取消"
      @ok="handleDissolve"
      @cancel="dissolveVisible = false"
    >
      <Alert type="error" style="margin-bottom: 16px"
             message="此操作不可恢复。解散后，团队成员关系将被移除，团队下的项目及其需求、用例、BUG 等数据将无法访问。"
      />
      <p style="margin-bottom: 8px; color: var(--color-text-2)">
        请输入团队名称
        <span style="font-weight: 600; color: var(--color-text-1)">{{ currentTeam?.teamName }}</span>
        以确认解散：
      </p>
      <Input
        v-model:value="dissolveConfirmText"
        placeholder="请输入完整团队名称"
        allow-clear
      />
    </Modal>

    <!-- 编辑团队弹窗 -->
    <Modal
      v-model:open="formVisible"
      title="编辑团队"
      :mask-closable="false"
      destroy-on-hidden
      @ok="handleSave"
    >
      <Form ref="formRef" :model="form" layout="vertical">
        <FormItem name="teamName" label="团队名称" :rules="rules.teamName">
          <Input v-model:value="form.teamName" placeholder="请输入团队名称" />
        </FormItem>
        <FormItem name="description" label="描述">
          <TextArea
            v-model:value="form.description"
            placeholder="请输入团队描述"
            :auto-size="{ minRows: 3, maxRows: 5 }"
          />
        </FormItem>
        <FormItem name="status" label="状态">
          <Switch
            :checked="form.status === 1"
            @change="onStatusChange"
          />
        </FormItem>
        <FormItem name="ownerId" label="团队管理员">
          <Select
            v-model:value="form.ownerId"
            placeholder="请选择团队管理员"
            show-search
            allow-clear
            option-filter-prop="label"
            :options="adminSelectOptions"
          />
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { Alert, App, Button, Card, Descriptions, DescriptionsItem, Empty, Form, FormItem, Input, Modal, Select, Space, Spin, Switch, Tag, TextArea } from 'antdv-next';
import type { FormInstance } from 'antdv-next';
import dayjs from 'dayjs';
import useTeamStore from '@/store/modules/team';
import useDataStore from '@/store/modules/nav';
import usePermission from '@/hooks/permission';
import useLoadState from '@/hooks/useLoadState';
import LoadError from '@/components/load-error/index.vue';
import { Team } from '@/types/domain/Team';
import type { TeamMemberVO } from '@/types/vo/TeamMemberVO';
import {
  getTeamList,
  updateTeam,
  deleteTeam,
  getTeamMembers,
} from '@/api/MyApi/team';

const router = useRouter();
const teamStore = useTeamStore();
const dataStore = useDataStore();
const permission = usePermission();

const props = defineProps<{ embeddedInWorkspace?: boolean }>();

const { loading, loadError, track } = useLoadState();
const { message } = App.useApp();
const teamList = ref<Team[]>([]);
const currentTeam = ref<Team | null>(null);

// 解散团队确认
const dissolveVisible = ref(false);
const dissolveConfirmText = ref('');
const dissolving = ref(false);

const formVisible = ref(false);
const formRef = ref<FormInstance>();
const form = ref<Team>(new Team());
const memberList = ref<TeamMemberVO[]>([]);
const adminMemberOptions = ref<TeamMemberVO[]>([]);

const adminSelectOptions = computed(() => adminMemberOptions.value.map((m) => ({
  label: m.username ? `${m.nickname || m.username} (${m.username})` : (m.nickname || m.username || ''),
  value: m.userId,
})));

const rules = {
  teamName: [
    { required: true, message: '请填写团队名称' },
    { max: 10, message: '团队名称长度最大为10' },
    { min: 5, message: '团队名称长度最小为5' },
    {
      pattern: /^[a-zA-Z0-9_一-龥]+$/,
      message: '团队名称只能包含汉字、字母、数字和下划线',
    },
  ],
};

// 个人团队不可解散；其余有 team:member:manage 即可解散（后端再次校验）
const canDissolve = computed(() => {
  if (!currentTeam.value) return false;
  if (currentTeam.value.isPersonal === 1) return false;
  return permission.hasPermission('team:member:manage');
});

const formatDate = (date?: Date | string) => {
  if (!date) return '-';
  return dayjs(date).format('YYYY-MM-DD HH:mm');
};

const loadMembers = async (teamId: number) => {
  try {
    const res: any = await getTeamMembers(teamId);
    if (res.code === 200 && res.data) {
      memberList.value = res.data || [];
    } else {
      memberList.value = [];
    }
  } catch (e) {
    console.error(e);
    memberList.value = [];
  }
};

const loadCurrentTeam = async () => {
  if (!teamStore.teamId) {
    currentTeam.value = null;
    return;
  }
  const res: any = await track(getTeamList());
  if (!res) {
    currentTeam.value = null;
    return;
  }
  teamList.value = res.data || [];
  currentTeam.value =
    teamList.value.find((t) => String(t.id) === String(teamStore.teamId)) || null;
};

const openEdit = async () => {
  if (!currentTeam.value) {
    message.warning('请先在顶部选择一个团队');
    return;
  }
  form.value = {
    ...currentTeam.value,
    status: currentTeam.value.status == null ? 1 : currentTeam.value.status,
  } as Team;

  if (currentTeam.value.id) {
    await loadMembers(currentTeam.value.id);
    // 团队管理员唯一来源是 team.owner_id；历史数据未迁移时兜底取成员中的 admin
    if (currentTeam.value.ownerId != null) {
      form.value.ownerId = Number(currentTeam.value.ownerId);
    } else {
      const admin = memberList.value.find(
        (m) => m.roleCode === 'admin' || m.roleCode === 'team_admin'
      );
      form.value.ownerId = admin?.userId ? Number(admin.userId) : undefined;
    }
    adminMemberOptions.value = memberList.value.filter((m) => m.status === 1);
  }

  formVisible.value = true;
};

const onStatusChange = (v: boolean) => {
  form.value.status = v ? 1 : 0;
};

const handleSave = async () => {
  try {
    await formRef.value?.validate();
  } catch {
    return;
  }
  // 负责人 ID 统一转为 number，避免 select 返回值类型不一致
  if (form.value.ownerId != null) {
    form.value.ownerId = Number(form.value.ownerId);
  }
  try {
    // 团队管理员随 team.owner_id 一并保存（后端校验新管理员必须是本团队成员）
    const res: any = await updateTeam(form.value);
    if (res.code !== 200) {
      message.error(res.msg || '更新失败');
      return;
    }

    message.success('更新成功');
    // 同步团队名到全局 store
    teamStore.setTeamName(form.value.teamName || '');
    await loadCurrentTeam();
    formVisible.value = false;
  } catch (e) {
    console.error(e);
    message.error('更新失败');
  }
};

const openDissolve = () => {
  dissolveConfirmText.value = '';
  dissolveVisible.value = true;
};

const handleDissolve = async () => {
  if (!currentTeam.value?.id) return;
  if (dissolveConfirmText.value !== currentTeam.value.teamName) return;
  dissolving.value = true;
  try {
    const res: any = await deleteTeam(currentTeam.value.id);
    if (res.code === 200) {
      message.success('团队已解散');
      dissolveVisible.value = false;
      // 切换到下一个可管理团队，没有则清空团队上下文
      const next = teamList.value.find(
        (t) => t.manageable && String(t.id) !== String(currentTeam.value?.id)
      );
      if (next?.id) {
        await teamStore.setTeam(String(next.id), next.teamName || '');
        await dataStore.fetchData();
      } else {
        teamStore.clearTeam();
      }
      router.replace({ name: 'TeamWorkspace' });
    } else {
      message.error(res.msg || '解散失败');
    }
  } catch (e) {
    console.error(e);
    message.error('解散失败');
  } finally {
    dissolving.value = false;
  }
};

watch(
  () => teamStore.teamId,
  () => {
    loadCurrentTeam();
  }
);

onMounted(() => {
  loadCurrentTeam();
});
</script>

<style scoped lang="less">
.team-setting {
  padding: 8px 20px 20px;

  &.embedded {
    padding: 0;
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

.info-card {
  border-radius: 10px;
  max-width: 720px;
}
</style>
