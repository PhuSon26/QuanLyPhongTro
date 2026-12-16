
import assert from 'node:assert/strict';

// Chỉ gọi emulator cục bộ, không dùng thông tin đăng nhập hay dữ liệu thật.
const project = 'demo-renthub-rules';
const host = process.env.FIRESTORE_EMULATOR_HOST;
if (!host || !/^(127\.0\.0\.1|localhost):\d+$/.test(host)) {
  throw new Error('Chỉ được chạy bộ kiểm thử với Firestore Emulator cục bộ');
}
const base = 'http://' + host + '/v1/projects/' + project + '/databases/(default)/documents';
let passed = 0;
const failures = [];
function token(user) {
  const now = Math.floor(Date.now() / 1000);
  const payload = {iss: 'https://securetoken.google.com/' + project, aud: project,
    iat: now, exp: now + 3600, auth_time: now, sub: user, user_id: user,
    email: user + '@example.com', email_verified: true,
    firebase: {sign_in_provider: 'password', identities: {email: [user + '@example.com']}}};
  return Buffer.from(JSON.stringify({alg: 'none', typ: 'JWT'})).toString('base64url') + '.'
    + Buffer.from(JSON.stringify(payload)).toString('base64url') + '.';
}
function encode(value) {
  if (value === null) return {nullValue: null};
  if (value instanceof Date) return {timestampValue: value.toISOString()};
  if (Array.isArray(value)) return {arrayValue: {values: value.map(encode)}};
  if (typeof value === 'string') return {stringValue: value};
  if (typeof value === 'boolean') return {booleanValue: value};
  if (typeof value === 'number') return Number.isInteger(value)
    ? {integerValue: String(value)} : {doubleValue: value};
  return {mapValue: {fields: Object.fromEntries(Object.entries(value).map(([k,v]) => [k, encode(v)]))}};
}
async function request(method, path, user, body, query = '') {
  const headers = {'Content-Type': 'application/json'};
  if (user) headers.Authorization = 'Bearer ' + (user === 'owner' ? 'owner' : token(user));
  const response = await fetch(base + (path.startsWith(':') ? '' : '/') + path + query, {
    method, headers, body: body === undefined ? undefined : JSON.stringify(body)
  });
  const result = await response.json();
  return {status: response.status, result};
}
async function set(path, user, data, fields) {
  const query = fields ? '?' + fields.map(f => 'updateMask.fieldPaths=' + encodeURIComponent(f)).join('&') : '';
  return request('PATCH', path, user, {fields: encode(data).mapValue.fields}, query);
}
async function query(collection, user, field, value) {
  const structuredQuery = {from: [{collectionId: collection}]};
  if (field) structuredQuery.where = {fieldFilter: {
    field: {fieldPath: field}, op: 'EQUAL', value: encode(value)}};
  return request('POST', ':runQuery', user, {structuredQuery});
}
async function check(name, operation, allow) {
  try {
    const response = await operation();
    const actual = response.status >= 200 && response.status < 300;
    assert.equal(actual, allow, JSON.stringify(response));
    if (!allow) assert.equal(response.status, 403, JSON.stringify(response));
    passed++;
    console.log('PASS ' + name);
  } catch (error) {
    failures.push(name + ': ' + error.message);
    console.error('FAIL ' + name + ': ' + error.message);
  }
}
const now = () => new Date();
const profile = (id, role) => ({uid:id, fullName:'Người dùng ' + id,
  email:id+'@example.com', phone:'0901234567', role, createdAt:now()});
const room = (landlordId, tenantId = '') => ({
  name:'Phòng 101', location:'TP.HCM', area:'20', price:'3000000', status:'Còn trống',
  maxOccupants:4, occupants:[], landlordId, landlordName:'Chủ trọ', landlordPhone:'0901234567',
  tenantId, tenantName:tenantId ? 'Người thuê' : '', tenantPhone:tenantId ? '0912345678' : '',
  images:[], imageUrl:''
});
const invoice = (landlordId, tenantId, roomId) => ({
  id:null, roomId, roomName:'Phòng 101', landlordId, tenantId, tenantName:'Người thuê',
  monthYear:'12/2026', roomPrice:3000000, status:'UNPAID', createdAt:Date.now(), paidAt:0,
  electricOld:10, electricNew:20, electricPrice:3000, waterOld:1, waterNew:3, waterPrice:10000,
  electricUsage:10, waterUsage:2, totalElectric:30000, totalWater:20000, totalAmount:3050000
});
const rental = () => ({
  roomId:'available', roomName:'Phòng 101', roomPrice:'3000000', roomLocation:'TP.HCM',
  landlordId:'landlord-a', landlordName:'Chủ trọ', landlordPhone:'0901234567',
  tenantId:'tenant-a', tenantName:'Người thuê', tenantPhone:'0912345678', tenantIdCard:'',
  startDate:'20/12/2026', duration:'6 tháng', price:'3000000', deposit:'3000000',
  occupants:[], note:'', status:'PENDING', createdAt:now()
});
const issue = id => ({
  id, issueId:id, roomId:'occupied', tenantId:'tenant-a', landlordId:'landlord-a',
  type:'Điện', title:'Hỏng đèn', description:'Đèn phòng không sáng', imageUrl:'',
  status:'PENDING', createdAt:now(), landlordNote:'', priority:'TRUNG BÌNH'
});
const announcement = (id, targetType='ALL') => ({
  id, landlordId:'landlord-a', landlordName:'Chủ trọ', title:'Thông báo', content:'Nội dung',
  category:'Chung', targetType,
  targetRoomIds:['occupied'],
  targetRoomNames:['Phòng 101'], createdAt:Date.now()
});
const notification = (id, type, referenceId, senderId, receiverId) => ({
  id, senderId, receiverId, senderName:'Người gửi', type, title:'Thông báo', body:'Nội dung',
  referenceId, extraData:'', createdAt:Date.now(), read:false
});

// Dữ liệu nền chỉ nạp bằng quyền quản trị của emulator.
for (const [id, role] of [['landlord-a','LANDLORD'], ['landlord-b','LANDLORD'],
  ['tenant-a','TENANT'], ['tenant-b','TENANT']]) {
  assert.equal((await set('users/'+id, 'owner', profile(id,role))).status, 200);
}
for (const [id, data] of [['available',room('landlord-a')],
  ['occupied',room('landlord-a','tenant-a')], ['foreign',room('landlord-b','tenant-b')]]) {
  assert.equal((await set('rooms/'+id,'owner',data)).status,200);
}
assert.equal((await set('rental_requests/rental-a','owner',rental())).status,200);
assert.equal((await set('invoices/invoice-a','owner',invoice('landlord-a','tenant-a','occupied'))).status,200);
assert.equal((await set('issues/issue-a','owner',issue('issue-a'))).status,200);
assert.equal((await set('announcements/all-a','owner',announcement('all-a'))).status,200);
assert.equal((await set('announcements/targeted-a','owner',announcement('targeted-a','SPECIFIC_ROOMS'))).status,200);
assert.equal((await set('notifications/notification-a','owner',
  notification('notification-a','INVOICE_NEW','invoice-a','landlord-a','tenant-a'))).status,200);

await check('Khách không đọc hồ sơ',()=>request('GET','users/tenant-a',null),false);
await check('Đọc hồ sơ chính mình',()=>request('GET','users/tenant-a','tenant-a'),true);
await check('Không đọc hồ sơ người khác',()=>request('GET','users/tenant-a','landlord-a'),false);
await check('Không liệt kê danh bạ',()=>query('users','tenant-a'),false);
await check('Không dò email qua số điện thoại trước đăng nhập',
  ()=>query('users',null,'phone','0901234567'),false);
await check('Cập nhật tên chính mình',()=>set('users/tenant-a','tenant-a',{fullName:'Tên mới'},['fullName']),true);
await check('Không đổi vai trò',()=>set('users/tenant-a','tenant-a',{role:'LANDLORD'},['role']),false);
await check('Không sửa UID',()=>set('users/tenant-a','tenant-a',{uid:'tenant-b'},['uid']),false);
await check('Không đổi thời điểm tạo',()=>set('users/tenant-a','tenant-a',{createdAt:now()},['createdAt']),false);
await check('Không chèn trường admin',()=>set('users/tenant-a','tenant-a',{isAdmin:true},['isAdmin']),false);
await check('Không xóa trường bắt buộc',()=>set('users/tenant-a','tenant-a',{},['fullName']),false);
await check('Không ghi tên quá dài',()=>set('users/tenant-a','tenant-a',{fullName:'x'.repeat(10000)},['fullName']),false);
await check('Không ghi sai kiểu',()=>set('users/tenant-a','tenant-a',{phone:123},['phone']),false);
await check('Không giả UID khi tạo',()=>set('users/fake','tenant-a',profile('fake','TENANT')),false);
await check('Không tạo hồ sơ admin',()=>set('users/new-admin','new-admin',profile('new-admin','ADMIN')),false);

// Commit hỗ trợ serverTimestamp đúng như FieldValue.serverTimestamp() trong Android.
async function register(id,role) {
  const data = profile(id,role); delete data.createdAt;
  return request('POST',':commit',id,{writes:[{
    update:{name:'projects/'+project+'/databases/(default)/documents/users/'+id,
      fields:encode(data).mapValue.fields},
    updateTransforms:[{fieldPath:'createdAt',setToServerValue:'REQUEST_TIME'}],
    currentDocument:{exists:false}
  }]});
}
await check('Đăng ký người thuê bằng serverTimestamp',()=>register('new-tenant','TENANT'),true);
await check('Đăng ký chủ trọ chỉ có quyền trên tài nguyên riêng',()=>register('new-landlord','LANDLORD'),true);
await check('Chủ trọ tạo phòng',()=>set('rooms/new-room','landlord-a',room('landlord-a')),true);
await check('Người thuê không tạo phòng',()=>set('rooms/bad-room','tenant-a',room('tenant-a')),false);
await check('Không giả chủ phòng khi tạo',()=>set('rooms/bad-owner','landlord-a',room('landlord-b')),false);
await check('Chủ trọ đọc phòng của mình',()=>request('GET','rooms/occupied','landlord-a'),true);
await check('Người thuê đọc phòng đang ở',()=>request('GET','rooms/occupied','tenant-a'),true);
await check('Không đọc thông tin người ở phòng khác',()=>request('GET','rooms/occupied','tenant-b'),false);
await check('Không tải toàn bộ dữ liệu phòng riêng tư',()=>query('rooms','tenant-b'),false);
await check('Truy vấn phòng theo chủ trọ',()=>query('rooms','landlord-a','landlordId','landlord-a'),true);
await check('Truy vấn phòng theo người thuê',()=>query('rooms','tenant-a','tenantId','tenant-a'),true);
await check('Không chiếm phòng',()=>set('rooms/occupied','landlord-a',{landlordId:'landlord-b'},['landlordId']),false);
await check('Không sửa phòng người khác',()=>set('rooms/occupied','landlord-b',{name:'Bị sửa'},['name']),false);
await check('Không ghi mảng sai kiểu',()=>set('rooms/occupied','landlord-a',{occupants:[123]},['occupants']),false);
await check('Không ghi quá số phần tử',()=>set('rooms/occupied','landlord-a',{images:Array(21).fill('https://example.com/a')},['images']),false);

// Duyệt yêu cầu và cập nhật phòng là hai ghi riêng, đúng luồng Android hiện tại.
await check('Đọc yêu cầu thuê của mình',()=>request('GET','rental_requests/rental-a','tenant-a'),true);
await check('Không đọc yêu cầu thuê người khác',()=>request('GET','rental_requests/rental-a','tenant-b'),false);
await check('Truy vấn yêu cầu theo chủ trọ',()=>query('rental_requests','landlord-a','landlordId','landlord-a'),true);
await check('Không truy vấn mọi yêu cầu PENDING',()=>query('rental_requests','landlord-a','status','PENDING'),false);
await check('Người thuê không tự duyệt',()=>set('rental_requests/rental-a','tenant-a',{status:'APPROVED'},['status']),false);
await check('Chủ trọ khác không duyệt',()=>set('rental_requests/rental-a','landlord-b',{status:'APPROVED'},['status']),false);
await check('Chủ trọ duyệt yêu cầu',()=>set('rental_requests/rental-a','landlord-a',{status:'APPROVED'},['status']),true);
await check('Không sửa người thuê khi duyệt',()=>set('rental_requests/rental-a','landlord-a',{tenantId:'tenant-b'},['tenantId']),false);
await check('Không đổi kết quả đã duyệt',()=>set('rental_requests/rental-a','landlord-a',{status:'REJECTED'},['status']),false);
await check('Cập nhật người ở sau khi duyệt',()=>set('rooms/available','landlord-a',
  {tenantId:'tenant-a',tenantName:'Người thuê',tenantPhone:'0912345678',status:'Đang thuê',occupants:[]},
  ['tenantId','tenantName','tenantPhone','status','occupants']),true);
await check('Người thuê xem hóa đơn chính mình',()=>request('GET','invoices/invoice-a','tenant-a'),true);
await check('Không xem hóa đơn người khác',()=>request('GET','invoices/invoice-a','tenant-b'),false);
await check('Truy vấn hóa đơn theo người thuê',()=>query('invoices','tenant-a','tenantId','tenant-a'),true);
await check('Truy vấn hóa đơn theo chủ trọ',()=>query('invoices','landlord-a','landlordId','landlord-a'),true);
await check('Không tải mọi hóa đơn',()=>query('invoices','tenant-a'),false);
await check('Chủ trọ tạo hóa đơn',()=>set('invoices/new-invoice','landlord-a',invoice('landlord-a','tenant-a','occupied')),true);
await check('Không tạo hóa đơn phòng khác',()=>set('invoices/bad-invoice','landlord-b',invoice('landlord-b','tenant-a','occupied')),false);
await check('Không tạo hóa đơn người thuê khác',()=>set('invoices/bad-tenant','landlord-a',invoice('landlord-a','tenant-b','occupied')),false);
await check('Người thuê không tự xác nhận đã trả',()=>set('invoices/invoice-a','tenant-a',{status:'PAID'},['status']),false);
await check('Chủ trọ xác nhận đã trả',()=>set('invoices/invoice-a','landlord-a',{status:'PAID'},['status']),true);
await check('Chủ trọ đổi UNPAID',()=>set('invoices/invoice-a','landlord-a',{status:'UNPAID'},['status']),true);
await check('Không đổi quyền sở hữu hóa đơn',()=>set('invoices/invoice-a','landlord-a',{landlordId:'landlord-b'},['landlordId']),false);
await check('Không ghi số tiền âm',()=>set('invoices/invoice-a','landlord-a',{roomPrice:-1},['roomPrice']),false);
await check('Không ghi sai tổng tiền',()=>set('invoices/invoice-a','landlord-a',{totalAmount:1},['totalAmount']),false);
await check('Người thuê tạo sự cố đúng phòng',()=>set('issues/new-issue','tenant-a',issue('new-issue')),true);
await check('Không giả người thuê báo sự cố',()=>set('issues/bad-issue','tenant-b',issue('bad-issue')),false);
await check('Chủ trọ nhận sự cố',()=>request('GET','issues/issue-a','landlord-a'),true);
await check('Không đọc sự cố phòng khác',()=>request('GET','issues/issue-a','landlord-b'),false);
await check('Truy vấn sự cố theo người thuê',()=>query('issues','tenant-a','tenantId','tenant-a'),true);
await check('Truy vấn sự cố theo chủ trọ',()=>query('issues','landlord-a','landlordId','landlord-a'),true);
await check('Không nghe toàn bộ sự cố',()=>query('issues','landlord-a'),false);
await check('Chủ trọ cập nhật trạng thái sự cố',()=>set('issues/issue-a','landlord-a',
  {status:'PROCESSING',landlordNote:'Đang sửa',updatedAt:now()},['status','landlordNote','updatedAt']),true);
await check('Người thuê không sửa phản hồi',()=>set('issues/issue-a','tenant-a',
  {landlordNote:'Giả mạo',updatedAt:now()},['landlordNote','updatedAt']),false);
await check('Không giả đường dẫn ảnh',()=>set('issues/issue-a','landlord-a',
  {imageUrl:'file:///private/file'},['imageUrl']),false);
await check('Chủ trọ đăng bản tin chung',()=>set('announcements/new-all','landlord-a',announcement('new-all')),true);
await check('Chủ trọ đăng bản tin theo phòng',()=>set('announcements/new-target','landlord-a',announcement('new-target','SPECIFIC_ROOMS')),true);
await check('Người thuê đúng phòng đọc bản tin ALL',()=>request('GET','announcements/all-a','tenant-a'),true);
await check('Người ngoài không đọc bản tin ALL',()=>request('GET','announcements/all-a','tenant-b'),false);
await check('Người thuê đúng phòng đọc bản tin riêng',()=>request('GET','announcements/targeted-a','tenant-a'),true);
await check('Không đọc bản tin riêng phòng khác',()=>request('GET','announcements/targeted-a','tenant-b'),false);
await check('Không giả tác giả bản tin',()=>set('announcements/fake-ann','landlord-b',announcement('fake-ann')),false);
await check('Người thuê không đăng bản tin chủ trọ',()=>set('announcements/tenant-ann','tenant-a',announcement('tenant-ann')),false);
await check('Không dùng ALL để đọc bản tin của chủ khác',()=>query('announcements','tenant-b','targetType','ALL'),false);
await check('Chủ trọ truy vấn bản tin chính mình',()=>query('announcements','landlord-a','landlordId','landlord-a'),true);
await check('Không tải mọi bản tin riêng',()=>query('announcements','tenant-b'),false);
await check('Gửi thông báo sự cố tới đúng chủ trọ',()=>set('notifications/new-issue-note','tenant-a',
  notification('new-issue-note','ISSUE_NEW','issue-a','tenant-a','landlord-a')),true);
await check('Không giả người gửi',()=>set('notifications/fake-sender','tenant-b',
  notification('fake-sender','ISSUE_NEW','issue-a','tenant-a','landlord-a')),false);
await check('Không gửi tới người không liên quan',()=>set('notifications/wrong-recipient','tenant-a',
  notification('wrong-recipient','ISSUE_NEW','issue-a','tenant-a','landlord-b')),false);
await check('Không giả thông báo SYSTEM',()=>set('notifications/fake-system','tenant-a',
  notification('fake-system','SYSTEM','issue-a','tenant-a','tenant-b')),false);
await check('Gửi thông báo hóa đơn tới đúng người thuê',()=>set('notifications/invoice-note','landlord-a',
  notification('invoice-note','INVOICE_NEW','invoice-a','landlord-a','tenant-a')),true);
await check('Gửi thông báo bản tin có phòng đối chiếu',()=>set('notifications/ann-note','landlord-a',
  {...notification('ann-note','ANNOUNCEMENT','targeted-a','landlord-a','tenant-a'),roomId:'occupied'}),true);
await check('Không gửi bản tin tới người thuê khác',()=>set('notifications/ann-bad','landlord-a',
  {...notification('ann-bad','ANNOUNCEMENT','targeted-a','landlord-a','tenant-b'),roomId:'occupied'}),false);
await check('Người nhận đọc thông báo',()=>request('GET','notifications/notification-a','tenant-a'),true);
await check('Không xem thông báo người khác',()=>request('GET','notifications/notification-a','tenant-b'),false);
await check('Truy vấn thông báo theo người nhận',()=>query('notifications','tenant-a','receiverId','tenant-a'),true);
await check('Đánh dấu đã đọc',()=>set('notifications/notification-a','tenant-a',{read:true},['read']),true);
await check('Không sửa nội dung thông báo',()=>set('notifications/notification-a','tenant-a',{body:'Bị sửa'},['body']),false);
await check('Không đổi người nhận',()=>set('notifications/notification-a','tenant-a',{receiverId:'tenant-b'},['receiverId']),false);
await check('Không ghi subcollection ngoài phạm vi',()=>set('users/tenant-a/private/data','tenant-a',{secret:'x'}),false);
await check('Không ghi collection ngoài danh sách',()=>set('admin/anything','landlord-a',{value:true}),false);
await check('Người nhận xóa thông báo',()=>request('DELETE','notifications/notification-a','tenant-a'),true);
// Rà lại các góc cạnh về dữ liệu, trạng thái, thời gian và người nhận.
await check('Không tạo bản tin ALL bỏ trống đối tượng nhận',()=>set('announcements/no-audience','landlord-a',
  {...announcement('no-audience'),targetRoomIds:[],targetRoomNames:[]}),false);
await check('Không chọn phòng của chủ trọ khác',()=>set('announcements/foreign-audience','landlord-a',
  {...announcement('foreign-audience'),targetRoomIds:['foreign'],targetRoomNames:['Phòng khác']}),false);
await check('Không gán ID phòng chứa đường dẫn',()=>set('announcements/path-injection','landlord-a',
  {...announcement('path-injection'),targetRoomIds:['../users/tenant-b'],targetRoomNames:['Sai']}),false);
await check('Không thêm trường lạ lúc cập nhật bản tin',()=>set('announcements/all-a','landlord-a',
  {otherField:'x'},['otherField']),false);
await check('Sửa nội dung bản tin của mình',()=>set('announcements/all-a','landlord-a',
  {content:'Nội dung mới'},['content']),true);
await check('Không sửa nội dung bản tin của người khác',()=>set('announcements/all-a','landlord-b',
  {content:'Giả mạo'},['content']),false);
await check('Không ghi nội dung bản tin quá dài',()=>set('announcements/all-a','landlord-a',
  {content:'x'.repeat(10001)},['content']),false);
await check('Không ghi URL ảnh sai giao thức trong mảng',()=>set('rooms/occupied','landlord-a',
  {images:['file:///private/file']},['images']),false);
await check('Không ghi giá hóa đơn vượt giới hạn',()=>set('invoices/invoice-a','landlord-a',
  {roomPrice:1e15},['roomPrice']),false);
await check('Không sửa createdAt hóa đơn',()=>set('invoices/invoice-a','landlord-a',
  {createdAt:Date.now()+10000},['createdAt']),false);
await check('Không sửa tenantId hóa đơn',()=>set('invoices/invoice-a','landlord-a',
  {tenantId:'tenant-b'},['tenantId']),false);
await check('Sửa hóa đơn bằng toàn bộ model đúng như Android',async()=>{
  const existing = await request('GET','invoices/invoice-a','owner');
  const data = invoice('landlord-a','tenant-a','occupied');
  data.createdAt = Number(existing.result.fields.createdAt.integerValue);
  data.id = 'invoice-a';
  return set('invoices/invoice-a','landlord-a',data);
},true);
await check('Không tự đánh dấu đã đọc khi tạo thông báo',()=>set('notifications/pre-read','landlord-a',
  {...notification('pre-read','INVOICE_NEW','invoice-a','landlord-a','tenant-a'),read:true}),false);
await check('Không giả thời điểm tạo thông báo quá cũ',()=>set('notifications/old-notification','landlord-a',
  {...notification('old-notification','INVOICE_NEW','invoice-a','landlord-a','tenant-a'),createdAt:1}),false);
await check('Không gửi thông báo bản tin thiếu roomId',()=>set('notifications/no-room','landlord-a',
  notification('no-room','ANNOUNCEMENT','all-a','landlord-a','tenant-a')),false);
await check('Không mở lại sự cố DONE',async()=>{
  const done = await set('issues/issue-a','landlord-a',
    {status:'DONE',updatedAt:now()},['status','updatedAt']);
  assert.equal(done.status,200);
  return set('issues/issue-a','landlord-a',{status:'PENDING',updatedAt:now()},['status','updatedAt']);
},false);
await check('Không sửa định danh sự cố',()=>set('issues/issue-a','landlord-a',
  {tenantId:'tenant-b',updatedAt:now()},['tenantId','updatedAt']),false);

// Tạo yêu cầu dùng cùng serverTimestamp với Android, không dùng thời gian máy khách.
async function createRental(id,user,data) {
  const fields = {...data}; delete fields.createdAt;
  return request('POST',':commit',user,{writes:[{
    update:{name:'projects/'+project+'/databases/(default)/documents/rental_requests/'+id,
      fields:encode(fields).mapValue.fields},
    updateTransforms:[{fieldPath:'createdAt',setToServerValue:'REQUEST_TIME'}],
    currentDocument:{exists:false}
  }]});
}
await check('Người thuê gửi yêu cầu mới',()=>createRental('new-rental','tenant-a',rental()),true);
await check('Không giả UID người thuê khi gửi yêu cầu',()=>createRental('fake-rental','tenant-b',rental()),false);
await check('Không tự tạo yêu cầu APPROVED',()=>createRental('pre-approved','tenant-a',
  {...rental(),status:'APPROVED'}),false);
await check('Không giả chủ trọ trên yêu cầu thuê',()=>createRental('fake-landlord','tenant-a',
  {...rental(),landlordId:'landlord-b'}),false);
await check('Không giả tiền thuê khác giá phòng',()=>createRental('fake-price','tenant-a',
  {...rental(),price:'1'}),false);
await check('Từ chối yêu cầu mới kèm lý do',()=>set('rental_requests/new-rental','landlord-a',
  {status:'REJECTED',rejectReason:'Phòng không phù hợp'},['status','rejectReason']),true);
await check('Người thuê hủy yêu cầu PENDING',async()=>{
  const created = await createRental('cancel-rental','tenant-a',rental());
  assert.equal(created.status,200);
  return request('DELETE','rental_requests/cancel-rental','tenant-a');
},true);
await check('Không xóa yêu cầu của người khác',()=>request('DELETE','rental_requests/rental-a','tenant-b'),false);
await check('Không có quyền truy cập subcollection mồ côi',
  ()=>request('GET','rooms/missing/notes/private','landlord-a'),false);
await check('Không ghi thời gian sự cố quá cũ',()=>set('issues/old-issue','tenant-a',
  {...issue('old-issue'),createdAt:new Date(1000)}),false);
console.log(JSON.stringify({passed,failed:failures.length,failures},null,2));
if (failures.length) process.exitCode=1;
