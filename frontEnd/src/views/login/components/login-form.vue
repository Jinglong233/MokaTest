<template>
  <div class="login-form-wrapper">
    <div class="login-form-title">{{ $t('login.form.title') }}</div>
    <div class="login-form-sub-title">{{ $t('login.form.subTitle') }}</div>
    <n-form
        ref="loginFormRef"
        :model="userInfo"
        class="login-form"
        label-placement="top"
    >
      <n-form-item
          path="username"
          :rule="[{ required: true, message: $t('login.form.userName.errMsg'), trigger: ['input', 'blur'] }]"
      >
        <n-input
            v-model:value="userInfo.username"
            :placeholder="$t('login.form.userName.placeholder')"
            @keydown.enter="handleSubmit"
        >
          <template #prefix>
            <n-icon :component="PersonOutline"/>
          </template>
        </n-input>
      </n-form-item>
      <n-form-item
          path="password"
          :rule="[{ required: true, message: $t('login.form.password.errMsg'), trigger: ['input', 'blur'] }]"
      >
        <n-input
            v-model:value="userInfo.password"
            type="password"
            show-password-on="click"
            clearable
            :placeholder="$t('login.form.password.placeholder')"
            @keydown.enter="handleSubmit"
        >
          <template #prefix>
            <n-icon :component="LockClosedOutline"/>
          </template>
        </n-input>
      </n-form-item>
      <n-space :size="16" vertical>
        <div class="login-form-password-actions">
          <n-checkbox v-model:checked="loginConfig.rememberPassword">
            {{ $t('login.form.rememberPassword') }}
          </n-checkbox>
          <n-button text type="primary" @click="handleForgetPassword">
            {{ $t('login.form.forgetPassword') }}
          </n-button>
        </div>
        <n-button
            class="login-submit-btn"
            type="primary"
            block
            :loading="loading"
            @click="handleSubmit"
        >
          {{ $t('login.form.login') }}
        </n-button>
      </n-space>
    </n-form>
  </div>
</template>

<script lang="ts" setup>
import {reactive, ref} from 'vue';
import {useRouter} from 'vue-router';
import type {FormInst} from 'naive-ui';
import {LockClosedOutline, PersonOutline} from '@vicons/ionicons5';
import {useI18n} from 'vue-i18n';
import {useStorage} from '@vueuse/core';
import {useUserStore} from '@/store';
import useLoading from '@/hooks/loading';
import type {LoginData} from '@/api/MyApi/user';
import {Message} from '@/ui/compat/message';

const router = useRouter();
const {t} = useI18n();
const {loading, setLoading} = useLoading();
const userStore = useUserStore();
const loginFormRef = ref<FormInst | null>(null);

const loginConfig = useStorage('login-config', {
  rememberPassword: true,
  username: '',
  password: '',
});
const userInfo = reactive({
  username: loginConfig.value.username,
  password: loginConfig.value.password,
});

const handleSubmit = async () => {
  if (loading.value) return;
  try {
    await loginFormRef.value?.validate();
  } catch {
    // 校验失败，错误信息已渲染在表单项下方
    return;
  }
  setLoading(true);
  try {
    const values: LoginData = {
      username: userInfo.username,
      password: userInfo.password,
    };
    await userStore.login(values);
    // 拉取当前登录用户信息（role 等），供后续 isSuperAdmin 等判断使用
    await userStore.info();
    const {rememberPassword} = loginConfig.value;
    // 实际生产环境需要进行加密存储。
    // The actual production environment requires encrypted storage.
    loginConfig.value.username = rememberPassword ? values.username : '';
    loginConfig.value.password = rememberPassword ? values.password : '';

    // 登录成功后根据角色进入不同首页
    if (userStore.role === 'super_admin') {
      await router.push({ name: 'AdminOverview' });
    } else {
      await router.push({ name: 'TeamWorkspace' });
    }
    Message.success(t('login.form.login.success'));
  } finally {
    setLoading(false);
  }
};

const handleForgetPassword = () => {
  Message.info('忘记密码请联系管理员重置');
};
</script>

<style lang="less" scoped>
.login-form {
  margin-top: 24px;

  &-wrapper {
    width: 380px;
    padding: 40px;
    background: #ffffff;
    border: 1px solid var(--color-border-2);
    border-radius: 12px;
    box-shadow: 0 12px 32px -12px rgba(29, 78, 216, 0.12);
  }

  &-title {
    color: var(--color-text-1);
    font-weight: 600;
    font-size: 28px;
    line-height: 36px;
    letter-spacing: -0.01em;
  }

  &-sub-title {
    margin-top: 8px;
    color: var(--color-text-3);
    font-size: 15px;
    line-height: 24px;
  }

  &-error-msg {
    height: 32px;
    color: rgb(var(--red-6));
    line-height: 32px;
  }

  &-password-actions {
    display: flex;
    align-items: center;
    justify-content: space-between;
  }

  // 控件节奏统一：输入框与按钮同高 44px、同圆角
  :deep(.n-input) {
    height: 44px;
    border-radius: 8px;
  }

  :deep(.login-submit-btn) {
    height: 44px;
    font-size: 16px;
    border-radius: 8px;
  }

  :deep(.n-button--text-type) {
    &:focus-visible {
      outline: 2px solid rgb(var(--primary-6));
      outline-offset: 2px;
      border-radius: 4px;
    }
  }
}
</style>
