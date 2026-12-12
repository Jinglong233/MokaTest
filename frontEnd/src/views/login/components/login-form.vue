<template>
  <div class="login-form-wrapper">
    <div class="login-form-title">{{ $t('login.form.title') }}</div>
    <div class="login-form-sub-title">{{ $t('login.form.subTitle') }}</div>
    <Form
        ref="loginFormRef"
        :model="userInfo"
        class="login-form"
        layout="vertical"
    >
      <FormItem name="username" :rules="usernameRules">
        <Input
            v-model:value="userInfo.username"
            :placeholder="$t('login.form.userName.placeholder')"
            @keydown.enter="handleSubmit"
        >
          <template #prefix>
            <PersonOutline/>
          </template>
        </Input>
      </FormItem>
      <FormItem name="password" :rules="passwordRules">
        <InputPassword
            v-model:value="userInfo.password"
            visibility-toggle
            allow-clear
            :placeholder="$t('login.form.password.placeholder')"
            @keydown.enter="handleSubmit"
        >
          <template #prefix>
            <LockClosedOutline/>
          </template>
        </InputPassword>
      </FormItem>
      <Space direction="vertical" :size="16" style="width: 100%">
        <div class="login-form-password-actions">
          <Checkbox v-model:checked="loginConfig.rememberPassword">
            {{ $t('login.form.rememberPassword') }}
          </Checkbox>
          <Button type="text" @click="handleForgetPassword">
            {{ $t('login.form.forgetPassword') }}
          </Button>
        </div>
        <Button
            class="login-submit-btn"
            type="primary"
            block
            :loading="loading"
            @click="handleSubmit"
        >
          {{ $t('login.form.login') }}
        </Button>
      </Space>
    </Form>
  </div>
</template>

<script lang="ts" setup>
import { computed, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import {
  App,
  Button,
  Checkbox,
  Form,
  FormItem,
  Input,
  InputPassword,
  Space,
} from 'antdv-next';
import type { FormInstance, Rule } from 'antdv-next';
import { LockClosedOutline, PersonOutline } from '@vicons/ionicons5';
import { useI18n } from 'vue-i18n';
import { useStorage } from '@vueuse/core';
import { useUserStore } from '@/store';
import useLoading from '@/hooks/loading';
import type { LoginData } from '@/api/MyApi/user';

const router = useRouter();
const { t } = useI18n();
const { message } = App.useApp();
const { loading, setLoading } = useLoading();
const userStore = useUserStore();
const loginFormRef = ref<FormInstance | null>(null);

const loginConfig = useStorage('login-config', {
  rememberPassword: true,
  username: '',
  password: '',
});
const userInfo = reactive({
  username: loginConfig.value.username,
  password: loginConfig.value.password,
});

const usernameRules = computed<Rule[]>(() => [
  { required: true, message: t('login.form.userName.errMsg'), trigger: 'blur' },
]);
const passwordRules = computed<Rule[]>(() => [
  { required: true, message: t('login.form.password.errMsg'), trigger: 'blur' },
]);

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
    const { rememberPassword } = loginConfig.value;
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
    message.success(t('login.form.login.success'));
  } catch {
    // 登录失败提示由请求拦截器统一处理
  } finally {
    setLoading(false);
  }
};

const handleForgetPassword = () => {
  message.info('忘记密码请联系管理员重置');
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

  :deep(.ant-form-item) {
    margin-bottom: 20px;
  }

  // 控件节奏统一：输入框与按钮同高 44px、同圆角
  :deep(.ant-input-affix-wrapper) {
    height: 44px;
    border-radius: 8px;
  }

  :deep(.ant-input-affix-wrapper .ant-input) {
    height: 100%;
  }

  :deep(.login-submit-btn) {
    height: 44px;
    font-size: 16px;
    border-radius: 8px;
  }

  :deep(.ant-btn-text:focus-visible) {
    outline: 2px solid rgb(var(--primary-6));
    outline-offset: 2px;
    border-radius: 4px;
  }
}
</style>
