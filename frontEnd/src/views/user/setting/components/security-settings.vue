<template>
  <n-list :bordered="false" :show-divider="false">
    <n-list-item>
      <div class="sec-row">
        <div class="sec-main">
          <div class="sec-title">登录密码</div>
          <div class="sec-desc">
            登录密码必须大于等于六个字符，小于等于20个字符。只能包含字母、数字和下划线
          </div>
        </div>
        <div class="sec-operation">
          <n-button text type="primary" @click="updatePasswordVisible = true">修改</n-button>
        </div>
      </div>
    </n-list-item>
  </n-list>

  <n-modal
      v-model:show="updatePasswordVisible"
      preset="dialog"
      title="修改密码"
      :mask-closable="false"
      positive-text="确定"
      negative-text="取消"
      @positive-click="handleUpdatePwd"
      @after-leave="resetPwdDialog"
  >
    <n-form :model="updatePasswordForm" ref="updatePasswordFormRef" label-placement="left" :label-width="100">
      <n-form-item
          path="oldPassword"
          label="原密码"
          :rules="[{ required: true, message: '请输入旧密码', trigger: ['input', 'blur'] }]"
      >
        <n-input
            v-model:value="updatePasswordForm.oldPassword"
            type="password"
            show-password-on="click"
        />
      </n-form-item>
      <n-form-item
          path="newPassword"
          label="新密码"
          :rules="[
            { required: true, message: '请输入新密码', trigger: ['input', 'blur'] },
            { min: 6, message: '密码长度不能小于6位', trigger: ['input', 'blur'] },
            { max: 20, message: '密码长度不能大于20位', trigger: ['input', 'blur'] },
            { pattern: /^[a-zA-Z0-9_]+$/, message: '密码只能包含字母、数字和下划线', trigger: ['input', 'blur'] },
            {
              validator: (_rule: any, value: string) => {
                if (value && value === updatePasswordForm.oldPassword) {
                  return new Error('新密码不能与原密码相同');
                }
                return true;
              },
              trigger: ['input', 'blur'],
            },
          ]"
      >
        <n-input
            v-model:value="updatePasswordForm.newPassword"
            type="password"
            show-password-on="click"
        />
      </n-form-item>
      <n-form-item
          path="confirmPassword"
          label="确认新密码"
          :rules="[
            { required: true, message: '请再次输入新密码', trigger: ['input', 'blur'] },
            {
              validator: (_rule: any, value: string) => {
                if (value !== updatePasswordForm.newPassword) {
                  return new Error('两次输入的密码不一致');
                }
                return true;
              },
              trigger: ['input', 'blur'],
            },
          ]"
      >
        <n-input
            v-model:value="updatePasswordForm.confirmPassword"
            type="password"
            show-password-on="click"
        />
      </n-form-item>
    </n-form>
  </n-modal>

</template>

<script lang="ts" setup>

import {ref} from "vue";
import {Message} from "@/ui/compat/message";
import {Modal} from "@/ui/compat/modal";
import type {FormInst} from 'naive-ui';
import {updatePassword} from "@/api/MyApi/user";
import {useUserStore} from "@/store";
import {useRouter} from "vue-router";

const userStore = useUserStore();

const router = useRouter();

const updatePasswordForm = ref({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const updatePasswordFormRef = ref<FormInst | null>(null);
const updatePasswordVisible = ref(false);

const resetPwdDialog = () => {
  updatePasswordForm.value = {
    oldPassword: '',
    newPassword: '',
    confirmPassword: '',
  }
  updatePasswordFormRef.value?.restoreValidation();
}

// 返回 false 阻止弹窗关闭
const handleUpdatePwd = async () => {
  try {
    await updatePasswordFormRef.value?.validate();
  } catch {
    return false;
  }
  try {
    const res: any = await updatePassword({
      oldPassword: updatePasswordForm.value.oldPassword,
      newPassword: updatePasswordForm.value.newPassword,
    });
    if (res.code === 200) {
      // 修改成功后明确告知，由用户确认后再登出，避免一闪而过的告别
      Modal.success({
        title: '密码已修改',
        content: '请使用新密码重新登录',
        okText: '重新登录',
        onOk: async () => {
          await userStore.logout();
          router.push({ name: 'login' });
        },
      });
      resetPwdDialog();
      return true;
    }
    Message.error(res.msg || '修改失败，请检查原密码是否正确');
    return false;
  } catch (e: any) {
    console.error(e);
    Message.error(e?.response?.data?.msg || '修改失败，请检查原密码是否正确');
    return false;
  }
}
</script>

<style scoped lang="less">
.sec-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  border-bottom: 1px solid var(--color-neutral-3);
  padding-bottom: 20px;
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
