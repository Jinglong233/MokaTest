<template>
  <div class="sec-row">
    <div class="sec-main">
      <div class="sec-title">登录密码</div>
      <div class="sec-desc">
        登录密码必须大于等于六个字符，小于等于20个字符。只能包含字母、数字和下划线
      </div>
    </div>
    <div class="sec-operation">
      <Button type="link" @click="updatePasswordVisible = true">修改</Button>
    </div>
  </div>

  <Modal
      :open="updatePasswordVisible"
      title="修改密码"
      :mask-closable="false"
      :confirm-loading="pwdSaving"
      ok-text="确定"
      cancel-text="取消"
      @ok="handleUpdatePwd"
      @cancel="updatePasswordVisible = false"
      @after-close="resetPwdDialog"
  >
    <Form
        ref="pwdFormRef"
        :model="updatePasswordForm"
        layout="horizontal"
        :label-col="{ style: { width: '100px' } }"
    >
      <FormItem
          name="oldPassword"
          label="原密码"
          :rules="oldPasswordRules"
      >
        <InputPassword v-model:value="updatePasswordForm.oldPassword"/>
      </FormItem>
      <FormItem
          name="newPassword"
          label="新密码"
          :rules="newPasswordRules"
      >
        <InputPassword v-model:value="updatePasswordForm.newPassword"/>
      </FormItem>
      <FormItem
          name="confirmPassword"
          label="确认新密码"
          :rules="confirmPasswordRules"
      >
        <InputPassword v-model:value="updatePasswordForm.confirmPassword"/>
      </FormItem>
    </Form>
  </Modal>

</template>

<script lang="ts" setup>

import {ref} from "vue";
import {App, Button, Form, FormItem, InputPassword, Modal} from "antdv-next";
import type {FormInstance, Rule} from 'antdv-next';
import {updatePassword} from "@/api/MyApi/user";
import {useUserStore} from "@/store";
import {useRouter} from "vue-router";

const userStore = useUserStore();
const { message, modal } = App.useApp();

const router = useRouter();

const updatePasswordForm = ref({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const pwdFormRef = ref<FormInstance | null>(null);
const updatePasswordVisible = ref(false);
const pwdSaving = ref(false);

const oldPasswordRules: Rule[] = [
  { required: true, message: '请输入旧密码', trigger: ['change', 'blur'] },
];

const newPasswordRules: Rule[] = [
  { required: true, message: '请输入新密码', trigger: ['change', 'blur'] },
  { min: 6, message: '密码长度不能小于6位', trigger: ['change', 'blur'] },
  { max: 20, message: '密码长度不能大于20位', trigger: ['change', 'blur'] },
  { pattern: /^[a-zA-Z0-9_]+$/, message: '密码只能包含字母、数字和下划线', trigger: ['change', 'blur'] },
  {
    validator: (_rule, value) => {
      if (value && value === updatePasswordForm.value.oldPassword) {
        return Promise.reject(new Error('新密码不能与原密码相同'));
      }
      return Promise.resolve();
    },
    trigger: ['change', 'blur'],
  },
];

const confirmPasswordRules: Rule[] = [
  { required: true, message: '请再次输入新密码', trigger: ['change', 'blur'] },
  {
    validator: (_rule, value) => {
      if (value !== updatePasswordForm.value.newPassword) {
        return Promise.reject(new Error('两次输入的密码不一致'));
      }
      return Promise.resolve();
    },
    trigger: ['change', 'blur'],
  },
];

const resetPwdDialog = () => {
  updatePasswordForm.value = {
    oldPassword: '',
    newPassword: '',
    confirmPassword: '',
  }
  pwdFormRef.value?.clearValidate();
}

const handleUpdatePwd = async () => {
  try {
    await pwdFormRef.value?.validate();
  } catch {
    return;
  }
  pwdSaving.value = true;
  try {
    const res: any = await updatePassword({
      oldPassword: updatePasswordForm.value.oldPassword,
      newPassword: updatePasswordForm.value.newPassword,
    });
    if (res.code === 200) {
      updatePasswordVisible.value = false;
      resetPwdDialog();
      // 修改成功后明确告知，由用户确认后再登出，避免一闪而过的告别
      modal.success({
        title: '密码已修改',
        content: '请使用新密码重新登录',
        okText: '重新登录',
        onOk: async () => {
          await userStore.logout();
          router.push({ name: 'login' });
        },
      });
    } else {
      message.error(res.msg || '修改失败，请检查原密码是否正确');
    }
  } catch (e: any) {
    // 业务失败由拦截器 reject 业务信封，优先展示后端返回的原因
    message.error(e?.msg || e?.response?.data?.msg || '修改失败，请检查原密码是否正确');
  } finally {
    pwdSaving.value = false;
  }
}
</script>

<style scoped lang="less">
.sec-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  box-sizing: border-box;
  border: 1px solid var(--color-border-2);
  border-radius: 10px;
  padding: 20px;
}

.sec-main {
  flex: 1;
  min-width: 0;
}

.sec-title {
  font-weight: 600;
  color: var(--color-text-1);
  margin-bottom: 8px;
}

.sec-desc {
  color: var(--color-text-3);
  line-height: 1.6;
}

.sec-operation {
  margin-right: 6px;
}
</style>
