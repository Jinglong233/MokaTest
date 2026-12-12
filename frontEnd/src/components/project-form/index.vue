<template>
  <Modal
    :open="visible"
    :title="form.id ? $t('components.projectForm.editTitle') : $t('components.projectForm.createTitle')"
    :confirm-loading="submitting"
    ok-text="确定"
    cancel-text="取消"
    destroy-on-hidden
    @ok="handleOk"
    @cancel="handleCancel"
  >
    <Form ref="formRef" :model="form" :rules="formRules" label-align="start">
      <FormItem name="projectName" :label="$t('components.projectForm.nameLabel')" required>
        <Input v-model:value="form.projectName" :placeholder="$t('components.projectForm.namePlaceholder')"/>
      </FormItem>
      <FormItem name="description" :label="$t('components.projectForm.descLabel')">
        <TextArea v-model:value="form.description" :placeholder="$t('components.projectForm.descPlaceholder')"/>
      </FormItem>
      <FormItem name="status" :label="$t('components.projectForm.statusLabel')" required>
        <Select v-model:value="form.status" :placeholder="$t('components.projectForm.statusPlaceholder')" :options="statusOptions"/>
      </FormItem>
      <FormItem
        v-if="canManageOwner"
        name="ownerId"
        :label="$t('components.projectForm.ownerLabel')"
      >
        <Select
          v-model:value="form.ownerId"
          :placeholder="$t('components.projectForm.ownerPlaceholder')"
          :options="ownerOptions"
          allow-clear
          show-search
          option-filter-prop="label"
        />
      </FormItem>
      <FormItem name="tagClassify" :label="$t('components.projectForm.tagLabel')">
        <Select
          v-model:value="form.tagClassify"
          mode="tags"
          style="width: 100%"
          :placeholder="$t('components.projectForm.tagPlaceholder')"
          :max-tag-count="3"
          allow-clear
          @change="validateTagNum"
        />
      </FormItem>
    </Form>
  </Modal>
</template>

<script setup lang="ts">
import { ref, watch, computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { App, Form, FormItem, Input, Modal, Select, TextArea } from 'antdv-next';
import type { FormInstance, Rule } from 'antdv-next';
import { Project } from '@/types/domain/Project';
import { addProject, updateProject } from '@/api/MyApi/project';
import { getTeamMembers } from '@/api/MyApi/team';
import useTeamStore from '@/store/modules/team';
import useDataStore from '@/store/modules/nav';

const { t } = useI18n();
const { message } = App.useApp();

const props = defineProps<{
  visible: boolean;
  project?: Project | null;
  canManageOwner?: boolean;
}>();

const emit = defineEmits<{
  (e: 'update:visible', visible: boolean): void;
  (e: 'success', project?: Project): void;
}>();

const visible = ref(props.visible);
const submitting = ref(false);

watch(
  () => props.visible,
  (val) => {
    visible.value = val;
  }
);

watch(
  () => visible.value,
  (val) => {
    emit('update:visible', val);
  }
);

const formRef = ref<FormInstance | null>(null);
const form = ref<Project>(new Project());
const teamMemberOptions = ref<any[]>([]);

const statusOptions = computed(() => [
  { value: 'ACTIVE', label: t('components.projectForm.statusActive') },
  { value: 'COMPLETED', label: t('components.projectForm.statusCompleted') },
  { value: 'SUSPENDED', label: t('components.projectForm.statusSuspended') },
]);

const ownerOptions = computed(() =>
  teamMemberOptions.value.map((m) => ({
    value: m.userId,
    label: m.username ? `${m.nickname || m.username} (${m.username})` : m.nickname || m.username,
  }))
);

const loadTeamMemberOptions = async () => {
  const teamId = useTeamStore().teamId;
  if (!teamId) {
    teamMemberOptions.value = [];
    return;
  }
  try {
    const res: any = await getTeamMembers(teamId);
    if (res.code === 200 && Array.isArray(res.data)) {
      // 超管不可被指定为项目管理员；但历史数据的 owner 可能是超管，需保留在选项中避免裸显示 id
      teamMemberOptions.value = res.data.filter(
        (m: any) =>
          !m.superAdmin || String(m.userId) === String(form.value.ownerId)
      );
    } else {
      teamMemberOptions.value = [];
    }
  } catch (e) {
    console.error(e);
    teamMemberOptions.value = [];
  }
};

const formRules = computed<Record<string, Rule[]>>(() => ({
  projectName: [{ required: true, message: t('components.projectForm.nameRequired') }],
  status: [{ required: true, message: t('components.projectForm.statusRequired') }],
}));

const resetForm = () => {
  formRef.value?.clearValidate();
  if (props.project) {
    form.value = { ...props.project };
    const tags = props.project.tagClassify;
    if (tags) {
      if (typeof tags === 'string') {
        try { form.value.tagClassify = JSON.parse(tags); }
        catch { form.value.tagClassify = []; }
      } else {
        form.value.tagClassify = tags;
      }
    }
  } else {
    form.value = new Project();
  }
};

watch(
  () => props.visible,
  (isVisible) => {
    if (isVisible) {
      resetForm();
      if (props.canManageOwner) {
        loadTeamMemberOptions();
      }
    }
  }
);

watch(
  () => props.project,
  () => {
    if (props.visible) {
      resetForm();
    }
  },
  { deep: true }
);

const handleCancel = () => {
  formRef.value?.clearValidate();
  visible.value = false;
};

const handleOk = async () => {
  try {
    await formRef.value?.validate();
  } catch {
    return;
  }

  submitting.value = true;
  try {
    if (form.value.id != null) {
      const result = await updateProject(form.value);
      if (result.data) {
        message.success(t('components.common.updateSuccess'));
        await useDataStore().fetchData();
        visible.value = false;
        emit('success', form.value);
      } else {
        message.error(t('components.common.updateFailed'));
      }
    } else {
      form.value.teamId = String(useTeamStore().teamId ?? '');
      const result = await addProject(form.value);
      if (result.data) {
        message.success(t('components.common.addSuccess'));
        await useDataStore().fetchData();
        visible.value = false;
        emit('success');
      } else {
        message.error(t('components.common.addFailed'));
      }
    }
  } finally {
    submitting.value = false;
  }
};

const validateTagNum = () => {
  const tags = form.value.tagClassify;
  if (Array.isArray(tags) && tags.length > 3) {
    form.value.tagClassify = tags.slice(0, 3);
    message.warning(t('components.projectForm.tagLimit'));
  }
};
</script>
