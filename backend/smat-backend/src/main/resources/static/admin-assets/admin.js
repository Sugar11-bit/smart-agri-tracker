(() => {
  const $ = id => document.getElementById(id);
  let token = null;
  let organizationId = null;
  let organizations = [];
  let data = {};
  let refreshVersion = 0;
  const base = '/api/v1/admin/catalog';
  const config = {
    farms: {title: 'Trang trại', fields: [['farmCode','Mã','text'],['farmName','Tên trang trại','text'],['addressText','Địa chỉ','text']], edit: ['farmName','addressText'], label: x => `${x.farm_code} · ${x.farm_name}`},
    plots: {title: 'Khu đất', fields: [['farmId','Trang trại','farms'],['plotCode','Mã','text'],['plotName','Tên khu đất','text'],['areaHectares','Diện tích (ha)','number']], edit: ['plotName','areaHectares'], label: x => `${x.plot_code} · ${x.plot_name} · ${x.area_hectares} ha`},
    plantings: {title: 'Đợt trồng', fields: [['plotId','Khu đất','plots'],['cropTypeId','Loại cây','crops'],['varietyId','Giống (tùy chọn)','varieties'],['plantingCode','Mã','text'],['plantedAt','Ngày trồng','date']], edit: ['plantedAt'], label: x => `${x.planting_code}`},
    'production-cycles': {title: 'Kỳ sản xuất', fields: [['plantingId','Đợt trồng','plantings'],['cycleCode','Mã','text'],['cycleYear','Năm','number'],['startDate','Bắt đầu','date'],['endDate','Kết thúc (tùy chọn)','date']], edit: ['cycleYear','startDate','endDate'], label: x => `${x.cycle_code} · ${x.cycle_year ?? ''}`}
  };
  const message = text => { $('message').textContent = text; };
  const query = (orgId = organizationId) => `organizationId=${encodeURIComponent(orgId)}`;
  async function request(url, options = {}) {
    const headers = {...(options.headers || {})};
    if (token) headers.Authorization = `Bearer ${token}`;
    if (options.body) headers['Content-Type'] = 'application/json';
    let response;
    try { response = await fetch(url, {...options, headers}); }
    catch { throw new Error('Không kết nối được Backend.'); }
    const raw = await response.text();
    let body;
    try { body = raw ? JSON.parse(raw) : null; } catch { body = null; }
    if (!response.ok) throw new Error(body?.message || body?.detail || `HTTP ${response.status}`);
    return body;
  }
  const json = (method, body) => ({method, body: JSON.stringify(body)});
  const report = fn => async (...args) => { try { await fn(...args); } catch (error) { message(`Lỗi: ${error.message}`); } };
  function button(label, action, danger = false) {
    const b = document.createElement('button'); b.type = 'button'; b.textContent = label;
    b.className = danger ? 'danger' : 'secondary'; b.addEventListener('click', report(action)); return b;
  }
  function row(text, actions = []) {
    const div = document.createElement('div'); div.className = 'row';
    const span = document.createElement('span'); span.textContent = text; div.append(span);
    const buttons = document.createElement('div'); buttons.className = 'actions'; buttons.append(...actions); div.append(buttons);
    return div;
  }
  async function loadOrganizations(selectId) {
    organizations = await request(`${base}/organizations`);
    const select = $('orgSelect'); select.replaceChildren();
    for (const org of organizations) select.add(new Option(`${org.org_name} (${org.org_code}) · ${org.status}`, String(org.id)));
    organizationId = selectId && organizations.some(x => x.id === selectId) ? selectId : organizations[0]?.id ?? null;
    if (organizationId) select.value = String(organizationId);
    $('workspace').hidden = false;
    await refresh();
  }
  async function refresh() {
    const orgId = organizationId;
    const version = ++refreshVersion;
    const cards = [...document.querySelectorAll('#workspace > .card')].slice(1);
    const currentOrg = organizations.find(org => org.id === orgId);
    const active = currentOrg?.status === 'ACTIVE';

    $('orgStatusBtn').textContent = active ? 'Ngưng tổ chức' : 'Kích hoạt tổ chức';
    $('orgStatusBtn').disabled = !currentOrg;
    $('orgEditBtn').disabled = !currentOrg;
    for (const card of cards) card.hidden = true;

    if (!active) {
      data = {};
      message(currentOrg ? 'Tổ chức đang tạm ngưng.' : 'Chưa có tổ chức để quản lý.');
      return;
    }

    $('orgReadiness').textContent = 'Đang tải dữ liệu của tổ chức…';
    try {
      const scope = query(orgId);
      const kinds = Object.keys(config);
      const [items, crops, varieties, members] = await Promise.all([
        Promise.all(kinds.map(kind => request(`${base}/${kind}?${scope}`))),
        request(`${base}/crop-types`),
        request(`${base}/crop-varieties`),
        request(`${base}/members?${scope}`),
      ]);
      const next = Object.fromEntries(kinds.map((kind, index) => [kind, items[index]]));
      const perPlot = await Promise.all(next.plots.map(async plot => [
        plot.id,
        await request(`/api/v1/admin/plot-assignments?${scope}&plotId=${plot.id}`),
      ]));
      if (version !== refreshVersion) return;
      data = {...next, crops, varieties, members, assignments: new Map(perPlot)};
      for (const kind of kinds) renderKind(kind);
      renderCrops();
      renderMembers();
      renderAssignments();
      renderReadiness();
      for (const card of cards) card.hidden = false;
    } catch (error) {
      if (version !== refreshVersion) return;
      $('orgReadiness').textContent = 'Không tải được dữ liệu của tổ chức. Hãy chọn lại tổ chức.';
      throw error;
    }
  }

  function renderReadiness() {
    const host = $('orgReadiness');
    host.replaceChildren();
    const activePlots = data.plots.filter(plot => plot.status === 'ACTIVE');
    if (!activePlots.length) {
      host.textContent = 'Chưa có khu đất hoạt động để Farmer sử dụng.';
      return;
    }
    for (const plot of activePlots) {
      const plantings = data.plantings.filter(item => item.plot_id === plot.id && item.status === 'ACTIVE');
      const activePlantingIds = new Set(plantings.map(item => item.id));
      const activeCycles = data['production-cycles'].filter(
        item => activePlantingIds.has(item.planting_id) && item.status === 'ACTIVE',
      );
      const hasFarmer = (data.assignments.get(plot.id) ?? []).some(assignment =>
        !assignment.endedAt && Date.parse(assignment.assignedAt) <= Date.now() &&
        data.members.some(member => member.membership_id === assignment.membershipId &&
          member.role === 'FARMER' && member.is_active),
      );
      const missing = [
        ...(!plantings.length ? ['bắt đầu đợt trồng'] : !activeCycles.length ? ['bắt đầu kỳ sản xuất'] : []),
        ...(!hasFarmer ? ['phân công Farmer'] : []),
      ];
      const status = missing.length ? `Cần ${missing.join(', ')}` : 'Sẵn sàng cho Farmer';
      host.append(row(`${plot.plot_name} · ${status}`));
    }
  }
  function fieldNode([key, label, type]) {
    const wrapper = document.createElement('label'); wrapper.textContent = label;
    let input;
    if (['farms','plots','plantings','crops','varieties'].includes(type)) {
      input = document.createElement('select');
      const items = data[type] || [];
      input.add(new Option('Chọn', ''));
      for (const item of items.filter(x => !x.status || x.status === 'ACTIVE')) {
        const name = item.farm_name || item.plot_name || (item.planting_code && `${item.planting_code} · ${data.plots.find(plot => plot.id === item.plot_id)?.plot_name ?? ''}`) || item.crop_name || item.variety_name;
        input.add(new Option(name, String(item.id)));
      }
    } else {
      input = document.createElement('input'); input.type = type;
      if (type === 'number') { input.step = key === 'areaHectares' ? '0.0001' : '1'; input.min = key === 'areaHectares' ? '0.0001' : '1'; }
    }
    input.name = key;
    input.required = !['addressText','varietyId','plantedAt','cycleYear','endDate'].includes(key);
    wrapper.append(input); return wrapper;
  }
  function bodyFromForm(form) {
    const body = {};
    for (const [key,value] of new FormData(form)) {
      const input = form.elements.namedItem(key);
      body[key] = value === '' ? null : (input?.type === 'number' || ['farmId','plotId','cropTypeId','varietyId','plantingId','membershipId'].includes(key)) ? Number(value) : value.trim();
    }
    return body;
  }
  function renderKind(kind) {
    const cfg = config[kind]; const host = $(`${kind}Form`); host.replaceChildren();
    const form = document.createElement('form'); form.className = 'form';
    form.append(...cfg.fields.map(fieldNode));
    const submit = document.createElement('button'); submit.textContent = `Thêm ${cfg.title}`; form.append(submit);
    const parentField = cfg.fields[0];
    if (['farms', 'plots', 'plantings'].includes(parentField[2]) &&
        !data[parentField[2]].some(item => item.status === 'ACTIVE')) {
      submit.disabled = true;
      const hint = document.createElement('p');
      hint.textContent = kind === 'production-cycles'
        ? 'Bắt đầu một đợt trồng trước khi thêm kỳ sản xuất.'
        : `Cần có ${parentField[1].toLowerCase()} đang hoạt động.`;
      host.append(hint);
    }
    if (kind === 'plantings') {
      const crop = form.elements.namedItem('cropTypeId');
      const variety = form.elements.namedItem('varietyId');
      const updateVarieties = () => {
        variety.replaceChildren(new Option('Không chọn giống', ''));
        for (const item of data.varieties.filter(x => x.crop_type_id === Number(crop.value)))
          variety.add(new Option(item.variety_name, String(item.id)));
      };
      crop.addEventListener('change', updateVarieties); updateVarieties();
    }
    form.addEventListener('submit', report(async event => {
      event.preventDefault();
      await request(`${base}/${kind}?${query()}`, json('POST',bodyFromForm(form)));
      message(`Đã thêm ${cfg.title}.`); await refresh();
    })); host.append(form);
    const list = $(`${kind}List`); list.replaceChildren();
    for (const item of data[kind]) {
      const actions = [button('Sửa', async () => {
        const body = {};
        for (const key of cfg.edit) {
          const snake = key.replace(/[A-Z]/g, c => `_${c.toLowerCase()}`);
          const value = prompt(`Sửa ${key}`, item[snake] ?? '');
          if (value === null) return;
          body[key] = ['areaHectares','cycleYear'].includes(key) ? (value ? Number(value) : null) : value || null;
        }
        await request(`${base}/${kind}/${item.id}?${query()}`, json('PUT',body));
        message('Đã sửa.'); await refresh();
      })];
      if ((kind === 'plantings' && ['PLANNED','ACTIVE'].includes(item.status)) ||
          (kind === 'production-cycles' && ['DRAFT','ACTIVE'].includes(item.status))) {
        const starting = ['PLANNED', 'DRAFT'].includes(item.status);
        const label = starting ? `Bắt đầu ${cfg.title.toLowerCase()}` : 'Hoàn tất';
        const startButton = button(label, async () => {
          await request(`${base}/${kind}/${item.id}/status?${query()}`, {method:'PATCH'});
          await refresh(); message(starting ? `Đã bắt đầu ${cfg.title.toLowerCase()}.` : 'Đã hoàn tất.');
        });
        if (starting && kind === 'production-cycles' &&
            !data.plantings.some(planting => planting.id === item.planting_id && planting.status === 'ACTIVE')) {
          startButton.disabled = true;
          startButton.title = 'Bắt đầu đợt trồng của kỳ này trước.';
        }
        actions.push(startButton);
      }
      if (!['INACTIVE','CANCELLED'].includes(item.status)) actions.push(button('Ngưng', async () => {
        if (!confirm(`Ngưng sử dụng ${cfg.label(item)}? Dữ liệu lịch sử sẽ được giữ.`)) return;
        await request(`${base}/${kind}/${item.id}?${query()}`, {method:'DELETE'});
        message('Đã ngưng sử dụng.'); await refresh();
      }, true));
      const parentName = kind === 'plantings'
        ? data.plots.find(plot => plot.id === item.plot_id)?.plot_name
        : kind === 'production-cycles'
          ? data.plantings.find(planting => planting.id === item.planting_id)?.planting_code
          : null;
      list.append(row([cfg.label(item), parentName, item.status].filter(Boolean).join(' · '), actions));
    }
    if (!data[kind].length) list.textContent = 'Chưa có dữ liệu.';
  }
  function renderCrops() {
    $('cropsList').replaceChildren(...data.crops.map(c => row(`${c.crop_code} · ${c.crop_name} · ${c.life_cycle}`, [
      button('Sửa', async () => {
        const cropName = prompt('Tên loại cây', c.crop_name); if (cropName === null) return;
        await request(`${base}/crop-types/${c.id}`, json('PUT',{cropName})); await refresh();
      }),
      button('Xóa', async () => {
        if (!confirm(`Xóa loại cây ${c.crop_name}? Chỉ xóa được khi chưa có dữ liệu liên quan.`)) return;
        await request(`${base}/crop-types/${c.id}`, {method:'DELETE'}); await refresh();
      }, true)
    ])));
    $('varietiesList').replaceChildren(...data.varieties.map(v => row(`${data.crops.find(c => c.id === v.crop_type_id)?.crop_name || v.crop_type_id} · ${v.variety_name}`, [
      button('Sửa', async () => {
        const varietyName = prompt('Tên giống', v.variety_name); if (varietyName === null) return;
        await request(`${base}/crop-varieties/${v.id}`, json('PUT',{varietyName})); await refresh();
      }),
      button('Xóa', async () => {
        if (!confirm(`Xóa giống ${v.variety_name}? Chỉ xóa được khi chưa có dữ liệu liên quan.`)) return;
        await request(`${base}/crop-varieties/${v.id}`, {method:'DELETE'}); await refresh();
      }, true)
    ])));
    $('varietyCrop').replaceChildren(new Option('Chọn loại cây',''));
    for (const c of data.crops) $('varietyCrop').add(new Option(c.crop_name,String(c.id)));
  }
  function renderMembers() {
    const host = $('membersList'); host.replaceChildren();
    for (const member of data.members) {
      const buttons = [button('Sửa tên', async () => {
        const fullName = prompt('Họ tên', member.full_name); if (fullName === null) return;
        await request(`${base}/members/${member.membership_id}?${query()}`, json('PUT',{fullName})); await refresh();
      })];
      if (member.role !== 'ADMIN') buttons.push(button(member.is_active ? 'Ngưng' : 'Kích hoạt', async () => {
        await request(`${base}/members/${member.membership_id}/active?${query()}`, json('PATCH',{active:!member.is_active})); await refresh();
      }, member.is_active));
      host.append(row(`${member.username} · ${member.full_name} · ${member.role} · ${member.is_active ? 'Hoạt động' : 'Ngưng'}`,buttons));
    }
    $('assignmentMember').replaceChildren(new Option('Chọn nhân sự',''));
    for (const m of data.members.filter(x => x.is_active && x.role !== 'ADMIN')) $('assignmentMember').add(new Option(`${m.full_name} · ${m.role}`,String(m.membership_id)));
    $('assignmentPlot').replaceChildren(new Option('Chọn khu đất',''));
    for (const p of data.plots.filter(x => x.status === 'ACTIVE')) $('assignmentPlot').add(new Option(p.plot_name,String(p.id)));
  }
  function renderAssignments() {
    const host = $('assignmentsList'); host.replaceChildren();
    for (const plot of data.plots) {
      const assignments = data.assignments.get(plot.id) ?? [];
      for (const a of assignments) {
        const person = data.members.find(x => x.membership_id === a.membershipId);
        const buttons = a.endedAt ? [] : [button('Kết thúc', async () => {
          await request(`/api/v1/admin/plot-assignments/${a.id}/end?${query()}`,{method:'PATCH'}); await refresh();
        })];
        host.append(row(`${plot.plot_name} · ${person?.full_name || a.membershipId} · ${a.endedAt ? 'Đã kết thúc' : 'Đang phân công'}`,buttons));
      }
    }
  }
  $('loginForm').addEventListener('submit', report(async event => {
    event.preventDefault(); const form = event.currentTarget;
    const body = {username:form.elements.namedItem('username').value.trim(),password:form.elements.namedItem('password').value};
    try {
      const result = await request('/api/v1/auth/login',json('POST',body)); token = result.accessToken;
      await request('/api/v1/auth/me'); $('loginCard').hidden = true; await loadOrganizations(); message('Đã đăng nhập Admin.');
    } finally { form.elements.namedItem('password').value = ''; }
  }));
  $('logoutBtn').addEventListener('click', () => {++refreshVersion; token = null; organizationId = null; data = {}; $('workspace').hidden = true; $('loginCard').hidden = false; message('Đã đăng xuất.');});
  $('orgSelect').addEventListener('change', report(async event => {organizationId = Number(event.target.value); await refresh();}));
  $('orgCreateBtn').addEventListener('click', report(async () => {
    const orgCode = prompt('Mã tổ chức mới'); if (orgCode === null) return;
    const orgName = prompt('Tên tổ chức mới'); if (orgName === null) return;
    const saved = await request(`${base}/organizations`,json('POST',{orgCode,orgName})); await loadOrganizations(saved.id); message('Đã tạo tổ chức.');
  }));
  $('orgEditBtn').addEventListener('click', report(async () => {
    const current = organizations.find(x => x.id === organizationId);
    const orgName = prompt('Tên tổ chức',current.org_name); if (orgName === null) return;
    await request(`${base}/organizations/${organizationId}`,json('PUT',{orgName})); await loadOrganizations(organizationId); message('Đã sửa tên tổ chức.');
  }));
  $('orgStatusBtn').addEventListener('click', report(async () => {
    const current = organizations.find(x => x.id === organizationId);
    const activate = current.status !== 'ACTIVE';
    if (!activate && !confirm('Tạm ngưng tổ chức? Các tài khoản của tổ chức sẽ không truy cập được cho tới khi kích hoạt lại.')) return;
    await request(`${base}/organizations/${organizationId}${activate ? '/activate' : ''}`,activate ? {method:'POST'} : {method:'DELETE'});
    await loadOrganizations(organizationId); message(activate ? 'Đã kích hoạt.' : 'Đã tạm ngưng.');
  }));
  $('cropForm').addEventListener('submit', report(async event => {
    event.preventDefault(); const form = event.currentTarget;
    await request(`${base}/crop-types`,json('POST',bodyFromForm(form)));
    form.reset(); await refresh(); message('Đã thêm loại cây.');
  }));
  $('varietyForm').addEventListener('submit', report(async event => {
    event.preventDefault(); const form = event.currentTarget;
    await request(`${base}/crop-varieties`,json('POST',bodyFromForm(form)));
    form.reset(); await refresh(); message('Đã thêm giống.');
  }));
  $('staffForm').addEventListener('submit', report(async event => {
    event.preventDefault(); const form = event.currentTarget; const body = bodyFromForm(form);
    try { await request(`/api/v1/admin/users?${query()}`,json('POST',body)); form.reset(); await refresh(); message('Đã thêm nhân sự.'); }
    finally { form.elements.namedItem('password').value = ''; }
  }));
  $('assignmentForm').addEventListener('submit', report(async event => {
    event.preventDefault(); const form = event.currentTarget;
    await request(`/api/v1/admin/plot-assignments?${query()}`,json('POST',bodyFromForm(form)));
    await refresh(); message('Đã phân công khu đất.');
  }));
})();
