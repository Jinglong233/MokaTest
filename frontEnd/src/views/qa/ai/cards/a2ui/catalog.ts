import { registerCatalog, type Catalog } from '@antdv-next/x-card';
import QueryCard from './QueryCard.vue';
import QueryList from './QueryList.vue';
import QueryEmpty from './QueryEmpty.vue';
import TraceCard from './TraceCard.vue';

export const QUERY_CATALOG_ID = 'local://moka-query';

export const QUERY_CATALOG: Catalog = {
  $id: QUERY_CATALOG_ID,
  title: 'MokaTest query result catalog',
  components: {
    QueryCard: {
      type: 'object',
      properties: {
        kind: { type: 'string' },
        count: { type: 'number' },
      },
      required: ['kind'],
    },
    QueryList: {
      type: 'object',
      properties: {
        kind: { type: 'string' },
        items: { type: 'array' },
      },
      required: ['kind', 'items'],
    },
    TraceCard: {
      type: 'object',
      properties: {
        data: { type: 'object' },
      },
      required: ['data'],
    },
    QueryEmpty: {
      type: 'object',
      properties: {},
    },
  },
};

export const queryCatalogComponents = {
  QueryCard,
  QueryList,
  TraceCard,
  QueryEmpty,
};

registerCatalog(QUERY_CATALOG);
