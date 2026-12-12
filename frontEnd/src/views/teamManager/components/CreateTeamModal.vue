<template>
  <!-- 新建团队弹窗（仅超管入口可见） -->
  <Modal
    v-model:open="visible"
    title="新建团队"
    :width="520"
    :mask-closable="false"
    :keyboard="false"
    :closable="false"
    destroy-on-hidden
  >
    <template #footer>
      <Button @click="handleCancel">取消</Button>
      <Button type="primary" :loading="submitting" @click="handleOkClick">确定</Button>
    </template>
    <Form
      ref="teamFormRef"
      :model="editingTeam"
      layout="vertical"
    >
      <FormItem label="团队名称" name="teamName" :rules="teamNameRules">
        <Input
          v-model:value="editingTeam.teamName"
          placeholder="请输入团队名称"
        />
      </FormItem>
      <FormItem label="团队描述" name="description">
        <TextArea
          v-model:value="editingTeam.description"
          placeholder="请输入团队描述"
        />
      </FormItem>
      <FormItem label="团队管理员" name="ownerId">
        <Select
          v-model:value="editingTeam.ownerId"
          placeholder="不指定时由您担任团队管理员"
          show-search
          allow-clear
          option-filter-prop="label"
          :options="userOptions"
        />
      </FormItem>
    </Form>
  </Modal>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import {
  App,
  Button,
  Form,
  FormItem,
  Input,
  Modal,
  Select,
  TextArea,
} from 'antdv-next';
import type { FormInstance, Rule } from 'antdv-next';
import { Team } from '@/types/domain/Team';
import { UserVO } from '@/types/vo/UserVO';
import { createTeam } from '@/api/MyApi/team';
import { getUserList } from '@/api/MyApi/user';

const props = defineProps<{
  visible: boolean;
}>();

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'success'): void;
}>();

const { message, modal } = App.useApp();

const visible = ref(props.visible);
watch(
  () => props.visible,
  (val) => {
    visible.value = val;
    if (val) {
      editingTeam.value = new Team();
      loadPlatformUsers();
    }
  }
);
watch(visible, (val) => emit('update:visible', val));

const teamFormRef = ref<FormInstance>();
const editingTeam = ref<Team>(new Team());
const platformUserOptions = ref<UserVO[]>([]);
const submitting = ref(false);

const userOptions = computed(() =>
  platformUserOptions.value
    .filter((u) => u.id != null)
    .map((u) => ({
      value: u.id as number,
      label: `${u.nickname || u.username || ''}${u.username ? ` (${u.username})` : ''}`,
    }))
);

const teamNameRules: Rule[] = [
  { required: true, message: '请填写团队名称', trigger: 'blur' },
  { min: 5, max: 10, message: '团队名称长度需为 5-10 个字符', trigger: 'blur' },
  {
    pattern: /^[a-zA-Z0-9_一-龥]+$/,
    message: '团队名称只能包含汉字、字母、数字和下划线',
    trigger: 'blur',
  },
];

const loadPlatformUsers = async () => {
  try {
    const res: any = await getUserList();
    if (res.code === 200 && res.data) {
      // 超管账号不作为团队负责人候选
      platformUserOptions.value = (res.data || []).filter(
        (u: UserVO) => u.role !== 'super_admin'
      );
    } else {
      platformUserOptions.value = [];
    }
  } catch (e) {
    console.error(e);
    platformUserOptions.value = [];
  }
};

const handleCancel = () => {
  // 已填写内容时关闭需确认，避免误点丢失
  const dirty =
    !!editingTeam.value.teamName ||
    !!editingTeam.value.description ||
    editingTeam.value.ownerId != null;
  if (dirty) {
    modal.confirm({
      title: '放弃创建',
      content: '已填写的内容尚未保存，确定放弃吗？',
      okText: '放弃',
      cancelText: '继续编辑',
      onOk: () => {
        visible.value = false;
      },
    });
    return;
  }
  visible.value = false;
};

const handleOkClick = async () => {
  try {
    await teamFormRef.value?.validate();
  } catch {
    // 校验失败，错误信息已渲染在表单项下方
    return;
  }
  submitting.value = true;
  try {
    const res: any = await createTeam(editingTeam.value);
    if (res.code === 200) {
      message.success('创建团队成功');
      visible.value = false;
      emit('success');
    } else {
      message.error(res.msg || '创建团队失败');
    }
  } catch (e) {
    console.error(e);
    message.error('创建团队失败');
  } finally {
    submitting.value = false;
  }
};
</script>
