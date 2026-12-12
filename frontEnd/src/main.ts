import {createApp} from 'vue';
import antdIcons from '@/ui/icons';
import globalComponents from '@/components';
import router from './router';
import store from './store';
import i18n from './locale';
import directive from './directive';
import App from './App.vue';
import '@/assets/style/global.less';
import '@/assets/style/arco-token-bridge.less';
import '@/api/interceptor';
import { setupMock } from '@/api/mock';
import '@icon-park/vue-next/styles/index.css';

setupMock();

const app = createApp(App);

app.use(antdIcons);

app.use(router);
app.use(store);
app.use(i18n);
app.use(globalComponents);
app.use(directive);

app.mount('#app');
