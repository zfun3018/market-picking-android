import { createHash, timingSafeEqual } from 'node:crypto';
import { createServer } from 'node:http';
import { readFileSync, mkdirSync, openSync, writeFileSync, fsyncSync, closeSync, renameSync, existsSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

const API = 'https://open.feishu.cn/open-apis';
const UUID = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i;
const STALL = /^[12](?:(?:0[1-9]|10)|XM|X|D|B|N)(?!00)([0-9]{2})(?:[.-][0-9]{1,4})?$/;
const digest = value => createHash('sha256').update(value).digest();
function fieldText(value) {
  if (Array.isArray(value)) return value.map(fieldText).join('');
  if (value && typeof value === 'object') return fieldText(value.text ?? value.name);
  return String(value ?? '').trim();
}
function cents(value) {
  const match = /^([0-9]+)(?:\.([0-9]{1,2}))?$/.exec(fieldText(value));
  if (!match) throw new Error('单价应为最多两位小数的非负金额');
  const result = Number(match[1]) * 100 + Number((match[2] ?? '').padEnd(2, '0'));
  if (!Number.isInteger(result) || result > 2147483647) throw new Error('单价超出范围');
  return result;
}
function rowTask(table, row) {
  const get = key => row.fields?.[table.fields[key]];
  const stall = fieldText(get('stall')).toUpperCase(), product = fieldText(get('product'));
  const kind = fieldText(get('kind')), quantity = Number(fieldText(get('quantity')));
  if (!/^rec[\w-]+$/.test(row.record_id ?? '') || !STALL.test(stall) || !product || product.length > 160
      || !Number.isInteger(quantity) || quantity < 1 || quantity > 1000000 || !['拿货','退货'].includes(kind)) {
    throw new Error('档口号、商品信息、数量或拿/退无效');
  }
  return { id: row.record_id, stall, product, quantity, priceCents: cents(get('price')), type: kind === '拿货' ? 'pickup' : 'return' };
}
function configureClient(config, request) {
  let cached;
  async function call(path, options = {}) {
    let response;
    try { response = await request(API + path, { ...options, signal: AbortSignal.timeout(12000), redirect: 'error' }); }
    catch { throw new Error('飞书连接超时或网络中断'); }
    const body = await response.json().catch(() => ({}));
    if (!response.ok || body.code !== 0) {
      const error = new Error(`飞书请求失败（${body.code ?? response.status}），请检查应用和文档权限`);
      error.code = body.code ?? response.status;
      // An explicit API rejection (permission, validation, throttling) did not create a record.
      // A transport error, malformed success or server error still has an unknown write outcome.
      error.definitive = (response.status >= 400 && response.status < 500)
        || (body.code >= 1254000 && body.code < 1255000)
        || (body.code >= 99991600 && body.code < 99991700) || body.code === 99991400;
      throw error;
    }
    return body;
  }
  async function token() {
    if (cached?.until > Date.now()) return cached.value;
    const result = await call('/auth/v3/tenant_access_token/internal', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ app_id: config.appId, app_secret: config.appSecret }),
    });
    if (!result.tenant_access_token) throw new Error('飞书未返回应用令牌');
    cached = { value: result.tenant_access_token, until: Date.now() + (result.expire - 60) * 1000 };
    return cached.value;
  }
  return async (path, method = 'GET', body) => {
    const execute = async () => call(path, { method, headers: {
      Authorization: `Bearer ${await token()}`, 'Content-Type': 'application/json',
    }, body: body === undefined ? undefined : JSON.stringify(body) });
    try { return await execute(); }
    catch (error) {
      // Do not automatically repeat a write whose result might be unknown.
      if (method !== 'GET' || ![401,99991663,99991668].includes(error.code)) throw error;
      cached = null; return execute();
    }
  };
}
async function validateFields(call, table, base) {
  const { data } = await call(`${base}/fields?page_size=100`);
  if (!Array.isArray(data?.items)) throw new Error('字段响应异常');
  const types = { stall: 1, product: 1, quantity: 2, price: 2, kind: 3 };
  for (const [key,type] of Object.entries(types)) {
    const field = data.items.find(item => item.field_name === table.fields[key]);
    if (!field || field.type !== type) throw new Error(`请检查“${table.fields[key]}”字段类型${key === 'stall' ? '，档口号必须为文本' : ''}`);
  }
}
async function pull(call, table, base) {
  const records = new Map(), seen = new Set(); let pageToken;
  do {
    const query = new URLSearchParams({ page_size: '500', view_id: table.viewId });
    if (pageToken) query.set('page_token',pageToken);
    const { data } = await call(`${base}/records?${query}`);
    if (!data || typeof data.has_more !== 'boolean' || !Array.isArray(data.items)) throw new Error('飞书记录响应异常');
    for (const row of data.items) {
      if (!row.fields || Object.values(row.fields).every(value => fieldText(value) === '')) continue;
      try { const task = rowTask(table,row); records.set(task.id,task); }
      catch (error) { throw new Error(`记录 ${row.record_id}：${error.message}。本次不替换手机清单`); }
    }
    pageToken = data.has_more ? data.page_token : undefined;
    if (data.has_more && (!pageToken || seen.has(pageToken) || seen.size >= 99)) throw new Error('记录分页异常，请缩小视图范围');
    seen.add(pageToken);
  } while (pageToken);
  return [...records.values()];
}
function journalStore(path) {
  const file = resolve(path); let entries = {};
  if (existsSync(file)) {
    entries = JSON.parse(readFileSync(file,'utf8'));
    if (!entries || typeof entries !== 'object' || Array.isArray(entries)) throw new Error('退货提交日志异常，请从备份恢复');
  }
  return {
    get: key => entries[key],
    put(key,value) {
      entries[key] = value; mkdirSync(dirname(file),{recursive:true});
      const temporary = file + '.tmp'; const fd = openSync(temporary,'w',0o600);
      try { writeFileSync(fd,JSON.stringify(entries)); fsyncSync(fd); } finally { closeSync(fd); }
      renameSync(temporary,file);
    },
  };
}
function draftValid(item) {
  return item && UUID.test(item.id) && typeof item.stall === 'string' && STALL.test(item.stall)
    && typeof item.product === 'string' && item.product.trim() && item.product.length <= 160
    && Number.isInteger(item.quantity) && item.quantity >= 1 && item.quantity <= 1000000
    && Number.isInteger(item.priceCents) && item.priceCents >= 1 && item.priceCents <= 2147483647;
}
function selectTable(defaultTable, source) {
  if (source === undefined || source === null) return defaultTable;
  if (['appToken','tableId','viewId'].some(key => typeof source[key] !== 'string' || !/^[a-zA-Z0-9]{1,100}$/.test(source[key]))) {
    throw new Error('多维表格标识无效，请重新配置链接');
  }
  return { ...defaultTable, appToken:source.appToken, tableId:source.tableId, viewId:source.viewId };
}
const tablePath = table => `/bitable/v1/apps/${encodeURIComponent(table.appToken)}/tables/${encodeURIComponent(table.tableId)}`;
const sourceInfo = table => ({appToken:table.appToken,tableId:table.tableId,viewId:table.viewId});
export async function resolveSource(call, defaults, value) {
  if (typeof value !== 'string' || value.length > 2048) throw new Error('请粘贴完整飞书多维表格链接');
  let url;
  try { url = new URL(value.trim()); } catch { throw new Error('链接格式无效'); }
  if (url.protocol !== 'https:' || !(url.hostname === 'feishu.cn' || url.hostname.endsWith('.feishu.cn'))
      || url.username || url.password || (url.port && url.port !== '443')) throw new Error('请使用 https:// 开头的飞书链接');
  const match = /^\/(wiki|base)\/([a-zA-Z0-9]+)\/?$/.exec(url.pathname);
  const tableId = url.searchParams.get('table'), viewId = url.searchParams.get('view');
  if (!match || !tableId || !viewId) throw new Error('请复制地址栏中包含 table 和 view 的完整链接，不使用分享视图链接');
  let appToken = match[2], title = '多维表格';
  if (match[1] === 'wiki') {
    const { data } = await call(`/wiki/v2/spaces/get_node?token=${encodeURIComponent(appToken)}`);
    if (data?.node?.obj_type !== 'bitable' || !data.node.obj_token) throw new Error('该知识库节点不是多维表格');
    appToken = data.node.obj_token; title = data.node.title || title;
  }
  const table = selectTable(defaults,{appToken,tableId,viewId});
  const base = tablePath(table);
  await validateFields(call,table,base);
  const { data } = await call(`${base}/views/${encodeURIComponent(viewId)}`);
  if (!data?.view || data.view.view_id !== viewId) throw new Error('目标视图不存在或没有访问权限');
  return {...sourceInfo(table),title,url:url.toString()};
}
export function createGateway(config, fetchFeishu = fetch) {
  const defaultTable = config.table;
  const table = defaultTable;
  if (!config.appId || !config.appSecret || typeof config.accessToken !== 'string' || config.accessToken.length < 24
      || !table?.appToken || !table.tableId || !table.viewId
      || ['stall','product','quantity','price','kind'].some(key => !table.fields?.[key])) throw new Error('请检查应用凭据、服务令牌与单表五列配置');
  const journal = journalStore(config.journalPath ?? './gateway/data/returns.json');
  const call = configureClient(config,fetchFeishu), auth = digest(`Bearer ${config.accessToken}`);
  const send = (res,status,data) => { res.writeHead(status,{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store'}); res.end(JSON.stringify(data)); };
  let syncing = false;
  const server = createServer(async (request,response) => {
    if (request.method === 'GET' && request.url === '/health') return send(response,200,{ok:true});
    if (request.method !== 'POST' || !['/api/sync','/api/source'].includes(request.url)) return send(response,404,{});
    if (!timingSafeEqual(auth,digest(request.headers.authorization ?? ''))) return send(response,401,{});
    if (syncing) return send(response,409,{error:'同步中，请稍后重试'});
    syncing = true;
    const created = {}, failed = [];
    try {
      const chunks = []; let length = 0;
      for await (const chunk of request) { length += chunk.length; if (length > 128*1024) return send(response,413,{}); chunks.push(chunk); }
      let payload;
      try { payload = JSON.parse(Buffer.concat(chunks).toString('utf8')); } catch { return send(response,400,{error:'请求格式无效'}); }
      if (request.url === '/api/source') {
        const source = await resolveSource(call,defaultTable,payload?.url);
        return send(response,200,{ok:true,protocol:4,source,defaultSource:sourceInfo(defaultTable)});
      }
      const table = selectTable(defaultTable,payload?.source), base = tablePath(table);
      const scope = createHash('sha256').update(table.appToken + '/' + table.tableId).digest('hex');
      const drafts = payload?.returns ?? [];
      if (!Array.isArray(drafts) || drafts.length > 20 || drafts.some(item => !draftValid(item))
          || new Set(drafts.map(item => item.id)).size !== drafts.length) return send(response,400,{error:'退货明细格式无效'});
      // Fully validate the source before any write; a read failure must not trigger a blind submit.
      await validateFields(call,table,base);
      let records = await pull(call,table,base);
      for (const draft of drafts) {
        const key = `${scope}/${draft.id}`;
        const fields = { [table.fields.stall]:draft.stall, [table.fields.product]:draft.product.trim(),
          [table.fields.quantity]:draft.quantity, [table.fields.price]:draft.priceCents/100, [table.fields.kind]:'退货' };
        const fingerprint = createHash('sha256').update(JSON.stringify(fields)).digest('hex');
        const previous = journal.get(key);
        if (previous && (previous.fingerprint !== fingerprint || previous.state !== 'retryable')) {
          if (previous.fingerprint !== fingerprint) failed.push({id:draft.id,message:'同一退货提交编号内容发生改变，请核对本机数据'});
          else if (previous.task) created[draft.id] = previous.task;
          else failed.push({id:draft.id,message:'有一条退货写入结果待核实，请先核对飞书，暂不重复创建。联系维护者核对提交日志。'});
          continue;
        }
        if (config.readOnly) { failed.push({id:draft.id,message:'服务处于只读模式'}); continue; }
        journal.put(key,{fingerprint,state:'uncertain',at:new Date().toISOString()});
        try {
          const { data } = await call(`${base}/records?client_token=${draft.id}`,'POST',{fields});
          const task = rowTask(table,{record_id:data?.record?.record_id,fields});
          journal.put(key,{fingerprint,state:'created',task,at:new Date().toISOString()});
          created[draft.id] = task;
        } catch (error) {
          if (error.definitive) journal.put(key,{fingerprint,state:'retryable',at:new Date().toISOString()});
          failed.push({id:draft.id,message:error.definitive
            ? `${error.message}。本机保留草稿，修正后可再次提交`
            : `${error.message}。退货保留待核实，请勿重新录入同一条`});
        }
      }
      if (drafts.length) records = await pull(call,table,base);
      send(response,200,{ok:true,protocol:4,source:sourceInfo(table),records,created,failed});
    } catch (error) { send(response,200,{ok:false,protocol:4,error:error.message,created,failed}); }
    finally { syncing = false; }
  });
  server.requestTimeout = 30000;
  server.headersTimeout = 15000;
  return server;
}
if (typeof process !== 'undefined' && process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const config = JSON.parse(readFileSync(process.env.MARKET_TABLE_CONFIG ?? './gateway/tables.local.json','utf8'));
  Object.assign(config,{appId:process.env.FEISHU_APP_ID,appSecret:process.env.FEISHU_APP_SECRET,
    accessToken:process.env.MARKET_ACCESS_TOKEN,readOnly:process.env.MARKET_READ_ONLY === 'true'});
  const port = Number(process.env.PORT ?? 4178), host = process.env.MARKET_HOST ?? '127.0.0.1';
  createGateway(config).listen(port,host,() => console.log(`Market gateway listening on ${host}:${port}`));
}
