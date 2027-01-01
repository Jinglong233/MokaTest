<template>
  <Form
      ref="formRef"
      :model="formData"
      class="form"
      layout="horizontal"
      :label-col="{ style: { width: '120px' } }"
  >
    <FormItem
        name="email"
        label="邮箱"
        :rules="emailRules"
    >
      <Input
          v-model:value="formData.email"
          placeholder="请输入邮箱地址"
      />
    </FormItem>
    <FormItem
        name="nickname"
        label="昵称"
        :rules="nicknameRules"
    >
      <Input
          v-model:value="formData.nickname"
          placeholder="请输入昵称"
      />
    </FormItem>
    <div class="form-actions">
      <Button type="primary" :loading="saving" @click="validate">
        保存
      </Button>
      <Button @click="reset">
        重置
      </Button>
    </div>
  </Form>
</template>

<script lang="ts" setup>
import { ref, watch } from 'vue';
import { App, Button, Form, FormItem, Input } from 'antdv-next';
import type { FormInstance, Rule } from 'antdv-next';
import { updateUserInfo } from '@/api/MyApi/user';

const props = defineProps({
  userInfo: {
    type: Object,
    required: true
  }
});
const emits = defineEmits(['refreshUserInfo']);

const { message } = App.useApp();

// 本地表单数据
const formData = ref({ ...props.userInfo });

// 监听父组件传入的 userInfo 变化，同步到本地（例如刷新数据后）
watch(() => props.userInfo, (newVal) => {
  formData.value = { ...newVal };
}, { deep: true, immediate: true });

const formRef = ref<FormInstance | null>(null);
const saving = ref(false);

const emailRules: Rule[] = [
  { required: true, message: '请输入邮箱', trigger: ['change', 'blur'] },
  { type: 'email', message: '邮箱格式不正确', trigger: ['change', 'blur'] },
];
const nicknameRules: Rule[] = [
  { required: true, message: '请输入昵称', trigger: ['change', 'blur'] },
];

const validate = async () => {
  try {
    await formRef.value?.validate();
  } catch {
    return;
  }
  saving.value = true;
  try {
    const updateRes: any = await updateUserInfo(formData.value);
    if (updateRes.code === 200) {
      message.success('更新成功');
      // 通知父组件刷新数据（此时父组件会重新获取最新数据并重新传入 userInfo）
      emits('refreshUserInfo');
    } else {
      message.error(updateRes.msg || '更新失败，请稍后重试');
    }
  } catch (e) {
    console.error(e);
    message.error('更新失败，请检查网络后重试');
  } finally {
    saving.value = false;
  }
};

const reset = () => {
  // 重置为最初传入的数据（即 props.userInfo 的副本）
  formData.value = { ...props.userInfo };
  formRef.value?.clearValidate();
};

</script>

<style scoped lang="less">
.form {
  width: 100%;
  max-width: 520px;
}

.form-actions {
  display: flex;
  gap: 8px;
  padding-left: 120px;
}
</style>
