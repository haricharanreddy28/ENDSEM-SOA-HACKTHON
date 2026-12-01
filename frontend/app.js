// CivicVote web client: plain JavaScript, talks only to the API Gateway.
const API = window.CIVICVOTE_API || 'http://localhost:8000';
const DEMO_ACCOUNTS = window.CIVICVOTE_DEMO_ACCOUNTS || [];

const state = {
  token: sessionStorage.getItem('civicvote.token'),
  user: null,
  elections: [],
  voters: [],
  results: [],
  votes: [],
  filter: 'ALL',
};

const $ = (selector) => document.querySelector(selector);

/** Builds a DOM element; text is always set with textContent (no HTML injection). */
function h(tag, props = {}, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(props || {})) {
    if (key === 'class') el.className = value;
    else if (key === 'style') el.setAttribute('style', value);
    else if (key.startsWith('on')) el.addEventListener(key.slice(2), value);
    else if (value === true) el.setAttribute(key, '');
    else if (value !== undefined && value !== null && value !== false) el.setAttribute(key, value);
  }
  for (const child of children.flat(Infinity)) {
    if (child === null || child === undefined || child === false) continue;
    el.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  return el;
}

const COLORS = ['#6366f1', '#0ea5e9', '#10b981', '#f59e0b', '#ef4444', '#8b5cf6', '#ec4899', '#14b8a6'];
function avatar(name, extraClass = '') {
  const text = String(name || '?');
  let hash = 0;
  for (const ch of text) hash = (hash * 31 + ch.charCodeAt(0)) >>> 0;
  const initials = text.split(/[\s._-]+/).filter(Boolean).slice(0, 2).map((p) => p[0].toUpperCase()).join('');
  return h('div', { class: 'avatar ' + extraClass, style: 'background:' + COLORS[hash % COLORS.length] }, initials || '?');
}

const pill = (text) => h('span', { class: 'pill ' + text }, text);
const formatDate = (iso) => iso ? new Date(iso + (iso.length === 10 ? 'T00:00:00' : '')).toLocaleDateString(undefined,
  { day: 'numeric', month: 'short', year: 'numeric' }) : '';
const electionName = (id) => (state.elections.find((e) => e.electionId === id) || {}).electionName || 'Election #' + id;

// ---------- API ----------

async function api(method, path, body) {
  const headers = {};
  if (state.token) headers.Authorization = 'Bearer ' + state.token;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  let response;
  try {
    response = await fetch(API + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch (e) {
    logCall(method, path, 0, 'network error');
    throw new Error('Cannot reach the API Gateway at ' + API + '. Is the backend running?');
  }
  const text = await response.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { data = { error: text }; }
  logCall(method, path, response.status, summarize(data));
  if (!response.ok) {
    if (response.status === 401 && state.user) {
      logout();
      throw new Error('Your session expired. Please sign in again.');
    }
    const fields = data && data.fields ? ': ' + Object.values(data.fields).join('; ') : '';
    throw new Error(((data && data.error) || response.statusText) + fields);
  }
  return data;
}

function summarize(data) {
  if (data === null) return '';
  if (Array.isArray(data)) return data.length + ' item(s)';
  if (data.error) return data.error;
  if (data.token) return 'token issued for ' + data.voterId;
  return JSON.stringify(data).slice(0, 160);
}

let logCount = 0;
function logCall(method, path, status, detail) {
  $('#log').prepend(h('li', {},
    h('span', { class: 'st s' + String(status)[0] }, status || 'ERR'),
    h('span', { class: 'm' }, method),
    h('span', {}, path),
    h('span', { class: 'd' }, detail)));
  $('#log-count').textContent = ++logCount;
}

function toast(message, type = 'info') {
  const icon = { success: '✓', error: '⚠', info: 'ℹ' }[type];
  const el = h('div', { class: 'toast ' + type }, h('b', {}, icon), h('span', {}, message));
  $('#toasts').append(el);
  setTimeout(() => el.remove(), type === 'error' ? 6000 : 3500);
}

/** Runs an action, shows a spinner on the button and any error as a toast. */
async function run(button, action, successMessage) {
  if (button) { button.disabled = true; button.classList.add('loading'); }
  try {
    const result = await action();
    if (successMessage) toast(successMessage, 'success');
    return result;
  } catch (e) {
    toast(e.message, 'error');
    return undefined;
  } finally {
    if (button) { button.disabled = false; button.classList.remove('loading'); }
  }
}

function confirmBox(title, text, yesLabel = 'Confirm') {
  const dialog = $('#confirm-dialog');
  $('#confirm-title').textContent = title;
  $('#confirm-text').textContent = text;
  $('#confirm-yes').textContent = yesLabel;
  dialog.showModal();
  return new Promise((resolve) => {
    const done = (answer) => {
      dialog.close();
      $('#confirm-yes').onclick = null;
      $('#confirm-no').onclick = null;
      resolve(answer);
    };
    $('#confirm-yes').onclick = () => done(true);
    $('#confirm-no').onclick = () => done(false);
  });
}

// ---------- Session ----------

function renderDemoAccounts() {
  const grid = $('#demo-accounts');
  grid.replaceChildren(...DEMO_ACCOUNTS.map((account) => h('button', {
    type: 'button', class: 'demo-btn' + (account.role === 'ADMIN' ? ' admin' : ''),
    onclick: (event) => run(event.currentTarget, () => login(account.id, account.password)),
  }, avatar(account.label), h('div', {}, h('b', {}, account.label + ' ', pill(account.role)), h('small', {}, account.hint)))));
}

async function login(voterId, password) {
  const result = await api('POST', '/auth/login', { voterId, password });
  state.token = result.token;
  sessionStorage.setItem('civicvote.token', state.token);
  await loadSession();
  toast('Signed in as ' + voterId, 'success');
}

async function loadSession() {
  state.user = await api('GET', '/auth/validate');
  $('#who').textContent = state.user.voterId;
  const role = $('#role');
  role.textContent = state.user.role;
  role.className = 'pill ' + state.user.role;
  $('#avatar').replaceWith(Object.assign(avatar(state.user.voterId), { id: 'avatar' }));
  $('#login-view').classList.add('hidden');
  $('#app-view').classList.remove('hidden');
  if (state.user.role === 'ADMIN') {
    setNav([['dashboard', 'Dashboard'], ['elections', 'Elections'], ['voters', 'Voters'], ['results', 'Results']]);
    await refreshAdmin();
    go('dashboard');
  } else {
    setNav([['ballot', 'My ballot'], ['results', 'Results']]);
    await refreshVoter();
    go('ballot');
  }
}

function logout() {
  state.token = null;
  state.user = null;
  sessionStorage.removeItem('civicvote.token');
  $('#app-view').classList.add('hidden');
  $('#login-view').classList.remove('hidden');
}

// ---------- Navigation ----------

function setNav(items) {
  $('#nav').replaceChildren(...items.map(([page, label]) => h('button', { 'data-page': page, onclick: () => go(page) }, label)));
}

function go(page) {
  document.querySelectorAll('.page').forEach((p) => p.classList.toggle('hidden', p.id !== 'page-' + page));
  document.querySelectorAll('#nav button').forEach((b) => b.classList.toggle('active', b.dataset.page === page));
  window.scrollTo({ top: 0, behavior: 'smooth' });
}

// ---------- Admin ----------

async function refreshAdmin() {
  const [elections, voters, results] = await Promise.all([
    api('GET', '/elections'), api('GET', '/auth/voters'), api('GET', '/results')]);
  state.elections = elections.sort((a, b) => b.electionId - a.electionId);
  state.voters = voters;
  state.results = results;
  renderDashboard();
  renderElections();
  renderVoters();
  renderResults();
}

function renderDashboard() {
  const count = (status) => state.elections.filter((e) => e.status === status).length;
  const published = new Set(state.results.map((r) => r.electionId)).size;
  const stat = (icon, bg, value, label) => h('div', { class: 'stat' },
    h('div', { class: 'stat-icon', style: 'background:' + bg }, icon), h('div', {}, h('b', {}, value), h('span', {}, label)));
  $('#stats').replaceChildren(
    stat('🗳️', '#eef2ff', state.elections.length, 'Elections'),
    stat('🟢', '#ecfdf5', count('OPEN'), 'Open for voting'),
    stat('👥', '#f0f9ff', state.voters.length, 'Registered voters'),
    stat('🏆', '#fffbeb', published, 'Results published'));
  const recent = state.elections.slice(0, 6);
  $('#dashboard-elections').replaceChildren(...(recent.length ? recent.map((e) => h('div', { class: 'list-row' },
    avatar(e.electionName),
    h('div', { class: 'grow' }, h('b', {}, e.electionName), h('small', {}, ' · ' + formatDate(e.electionDate) + ' · '
      + e.candidates.length + ' candidate(s)')),
    pill(e.status))) : [emptyState('🗳️', 'No elections yet', 'Create your first election to get started.')]));
}

function emptyState(icon, title, text) {
  return h('div', { class: 'empty' }, h('span', { class: 'big' }, icon), h('b', {}, title), h('div', {}, text));
}

function renderElections() {
  const filters = ['ALL', 'PENDING', 'OPEN', 'CLOSED'];
  $('#election-filters').replaceChildren(...filters.map((f) => h('button', {
    class: 'chip-btn' + (state.filter === f ? ' active' : ''),
    onclick: () => { state.filter = f; renderElections(); },
  }, f === 'ALL' ? 'All (' + state.elections.length + ')'
    : f[0] + f.slice(1).toLowerCase() + ' (' + state.elections.filter((e) => e.status === f).length + ')')));
  const shown = state.elections.filter((e) => state.filter === 'ALL' || e.status === state.filter);
  $('#election-cards').replaceChildren(...(shown.length ? shown.map(electionCard)
    : [emptyState('📭', 'Nothing here', 'No elections match this filter.')]));
}

function electionCard(e) {
  const pending = e.status === 'PENDING';
  const hasResults = state.results.some((r) => r.electionId === e.electionId);
  const candidates = e.candidates.map((c) => h('div', { class: 'candidate' }, avatar(c.name),
    h('div', { class: 'grow' }, h('b', {}, c.name), h('small', {}, c.candidateCode + (c.party ? ' · ' + c.party : ''))),
    pending ? h('button', { class: 'icon-btn', title: 'Remove candidate', onclick: (ev) => removeCandidate(ev.currentTarget, e, c) }, '✕') : null));

  const actions = [];
  if (pending) {
    actions.push(h('button', { class: 'btn btn-success btn-sm', onclick: (ev) => changeStatus(ev.currentTarget, e, 'OPEN') }, '▶ Open voting'));
    actions.push(h('button', { class: 'btn btn-danger btn-sm', onclick: (ev) => deleteElection(ev.currentTarget, e) }, 'Delete'));
  } else if (e.status === 'OPEN') {
    actions.push(h('button', { class: 'btn btn-warn btn-sm', onclick: (ev) => changeStatus(ev.currentTarget, e, 'CLOSED') }, '■ Close voting'));
  } else if (hasResults) {
    actions.push(h('button', { class: 'btn btn-ghost btn-sm', onclick: () => go('results') }, '📊 View results'));
  } else {
    actions.push(h('button', { class: 'btn btn-primary btn-sm', onclick: (ev) => tally(ev.currentTarget, e) }, '📊 Tally results'));
  }

  let addForm = null;
  if (pending) {
    addForm = h('form', { class: 'add-candidate', onsubmit: (ev) => addCandidate(ev, e) },
      h('input', { name: 'candidateCode', placeholder: 'Code', required: true, pattern: '[A-Za-z0-9_-]{1,64}', title: 'Letters, digits, _ or -' }),
      h('input', { name: 'name', placeholder: 'Candidate name', required: true }),
      h('input', { name: 'party', placeholder: 'Party' }),
      h('button', { class: 'btn btn-ghost btn-sm', type: 'submit' }, 'Add'));
  }

  return h('div', { class: 'card' },
    h('div', { class: 'card-top' },
      h('div', {}, h('h3', {}, e.electionName), h('div', { class: 'card-sub' }, '#' + e.electionId + ' · ' + formatDate(e.electionDate))),
      pill(e.status)),
    h('div', { class: 'candidates' }, candidates.length ? candidates
      : h('div', { class: 'muted tiny' }, 'No candidates yet. Add at least one before opening.')),
    addForm,
    h('div', { class: 'card-actions' }, actions));
}

async function changeStatus(button, election, status) {
  if (status === 'CLOSED' && !await confirmBox('Close voting?', 'Voters will no longer be able to vote in "'
    + election.electionName + '". A closed election cannot be reopened.', 'Close voting')) return;
  await run(button, async () => {
    await api('PUT', '/elections/' + election.electionId,
      { electionName: election.electionName, electionDate: election.electionDate, status });
    await refreshAdmin();
  }, status === 'OPEN' ? 'Voting is open for "' + election.electionName + '"' : 'Voting closed');
}

async function deleteElection(button, election) {
  if (!await confirmBox('Delete election?', '"' + election.electionName + '" and its candidates will be removed.', 'Delete')) return;
  await run(button, async () => {
    await api('DELETE', '/elections/' + election.electionId);
    await refreshAdmin();
  }, 'Election deleted');
}

async function addCandidate(event, election) {
  event.preventDefault();
  const form = new FormData(event.target);
  await run(event.target.querySelector('button'), async () => {
    await api('POST', '/elections/' + election.electionId + '/candidates', {
      candidateCode: form.get('candidateCode').trim(), name: form.get('name').trim(),
      party: form.get('party').trim() || null,
    });
    await refreshAdmin();
  }, 'Candidate added');
}

async function removeCandidate(button, election, candidate) {
  await run(button, async () => {
    await api('DELETE', '/elections/' + election.electionId + '/candidates/' + candidate.candidateId);
    await refreshAdmin();
  }, candidate.name + ' removed');
}

async function tally(button, election) {
  await run(button, async () => {
    await api('POST', '/results/election/' + election.electionId + '/tally');
    await refreshAdmin();
    go('results');
  }, 'Results published for "' + election.electionName + '"');
}

// ----- Voters -----

function renderVoters() {
  const query = $('#voter-search').value.trim().toLowerCase();
  const shown = state.voters.filter((v) => v.voterId.toLowerCase().includes(query));
  const body = $('#voters-body');
  if (!shown.length) {
    body.replaceChildren(h('tr', {}, h('td', { colspan: 5 }, emptyState('👥', 'No voters found', 'Register voters to let them vote.'))));
    return;
  }
  body.replaceChildren(...shown.map((v) => h('tr', {},
    h('td', {}, h('div', { class: 'who' }, avatar(v.voterId), v.voterId)),
    h('td', {}, v.eligibleElectionIds.map((id) => h('span', { class: 'tag', title: electionName(id) }, '#' + id))),
    h('td', {}, h('span', { class: 'pill ' + (v.enabled ? 'OPEN' : 'CLOSED') }, v.enabled ? 'Active' : 'Disabled')),
    h('td', { class: 'muted' }, v.createdAt ? new Date(v.createdAt).toLocaleDateString() : ''),
    h('td', { style: 'text-align:right; white-space:nowrap' },
      h('button', { class: 'btn btn-ghost btn-sm', onclick: (ev) => setVoterEnabled(ev.currentTarget, v, !v.enabled) },
        v.enabled ? 'Disable' : 'Enable'), ' ',
      h('button', { class: 'btn btn-danger btn-sm', onclick: (ev) => deleteVoter(ev.currentTarget, v) }, 'Delete')))));
}

async function setVoterEnabled(button, voter, enabled) {
  await run(button, async () => {
    await api('PUT', '/auth/voters/' + encodeURIComponent(voter.voterId), { enabled });
    await refreshAdmin();
  }, voter.voterId + (enabled ? ' enabled' : ' disabled'));
}

async function deleteVoter(button, voter) {
  if (!await confirmBox('Delete voter?', voter.voterId + ' will no longer be able to sign in.', 'Delete')) return;
  await run(button, async () => {
    await api('DELETE', '/auth/voters/' + encodeURIComponent(voter.voterId));
    await refreshAdmin();
  }, 'Voter deleted');
}

// ---------- Results ----------

function resultCard(electionId, results, title) {
  const sorted = [...results].sort((a, b) => b.voteCount - a.voteCount);
  const total = sorted.reduce((sum, r) => sum + r.voteCount, 0);
  const top = sorted.length ? sorted[0].voteCount : 0;
  const leaders = sorted.filter((r) => r.voteCount === top && top > 0);
  const banner = leaders.length === 1
    ? h('div', { class: 'winner' }, h('span', { class: 'trophy' }, '🏆'),
      h('div', {}, h('small', {}, 'WINNER'), h('b', {}, leaders[0].candidateName), h('div', { class: 'tiny' },
        top + ' of ' + total + ' votes (' + Math.round(100 * top / total) + '%)')))
    : leaders.length > 1
      ? h('div', { class: 'winner' }, h('span', { class: 'trophy' }, '🤝'),
        h('div', {}, h('small', {}, 'TIE'), h('b', {}, leaders.map((r) => r.candidateName).join(' & '))))
      : h('div', { class: 'muted' }, 'No votes were cast.');
  const rows = sorted.map((r) => h('div', { class: 'bar-row' + (r.voteCount === top && top > 0 ? ' first' : '') },
    h('div', { class: 'bar-label' }, r.candidateName, h('small', {}, r.candidateId)),
    h('div', { class: 'bar-track' }, h('div', { class: 'bar-fill', style: 'width:0%', 'data-width': (top ? 100 * r.voteCount / top : 0) + '%' })),
    h('div', { class: 'bar-count' }, r.voteCount + (total ? ' · ' + Math.round(100 * r.voteCount / total) + '%' : ''))));
  return h('div', { class: 'panel result-card' },
    h('div', { class: 'panel-head' }, h('h3', {}, title || electionName(electionId)), h('span', { class: 'muted tiny' },
      total + ' vote(s) · election #' + electionId)),
    banner, rows,
    h('details', { class: 'cert' }, h('summary', {}, 'Audit certificates'),
      sorted.map((r) => h('div', {}, r.candidateId + ': ' + r.auditCertificate))));
}

function animateBars() {
  requestAnimationFrame(() => document.querySelectorAll('.bar-fill[data-width]').forEach((bar) => {
    bar.style.width = bar.dataset.width;
  }));
}

function renderResults() {
  const byElection = new Map();
  for (const r of state.results) {
    if (!byElection.has(r.electionId)) byElection.set(r.electionId, []);
    byElection.get(r.electionId).push(r);
  }
  const ids = [...byElection.keys()].sort((a, b) => b - a);
  $('#results-list').replaceChildren(...(ids.length ? ids.map((id) => resultCard(id, byElection.get(id)))
    : [h('div', { class: 'panel' }, emptyState('📊', 'No results yet', 'Close an election and tally it to publish results.'))]));
  animateBars();
}

// ---------- Voter ----------

async function refreshVoter() {
  state.votes = await api('GET', '/votes/voter/' + encodeURIComponent(state.user.voterId));
  const ids = state.user.eligibleElectionIds || [];
  const elections = await Promise.all(ids.map((id) => api('GET', '/elections/' + id).catch(() => null)));
  state.elections = elections.filter(Boolean).sort((a, b) => b.electionId - a.electionId);
  const closed = state.elections.filter((e) => e.status === 'CLOSED');
  const results = await Promise.all(closed.map((e) => api('GET', '/results/election/' + e.electionId).catch(() => [])));
  state.results = results.flat();
  renderBallots();
  renderReceipts();
  renderResults();
}

function renderBallots() {
  const voted = new Map(state.votes.map((v) => [v.electionId, v]));
  const open = state.elections.filter((e) => e.status === 'OPEN');
  $('#ballot-title').textContent = open.length ? 'My ballot' : 'My elections';
  const cards = state.elections.map((e) => {
    const head = h('div', { class: 'ballot-head' },
      h('div', {}, h('h3', {}, e.electionName), h('div', { class: 'card-sub' }, formatDate(e.electionDate))), pill(e.status));
    const vote = voted.get(e.electionId);
    if (vote) {
      const candidate = e.candidates.find((c) => c.candidateCode === vote.candidateId);
      return h('div', { class: 'ballot' }, head, h('div', { class: 'voted' }, h('div', { class: 'check' }, '✓'),
        h('div', {}, h('b', {}, 'You voted for ' + (candidate ? candidate.name : vote.candidateId)),
          h('div', { class: 'tiny muted' }, 'Recorded ' + new Date(Number(vote.timestamp)).toLocaleString()))));
    }
    if (e.status === 'PENDING') {
      return h('div', { class: 'ballot' }, head, h('p', { class: 'muted' }, 'Voting has not opened yet.'));
    }
    if (e.status === 'CLOSED') {
      return h('div', { class: 'ballot' }, head, h('p', { class: 'muted' }, 'Voting has closed. ',
        h('button', { class: 'btn btn-link', onclick: () => go('results') }, 'See results →')));
    }
    const form = h('form', { onsubmit: (ev) => castVote(ev, e) },
      h('div', { class: 'choices' }, e.candidates.map((c) => h('label', { class: 'choice' },
        h('input', { type: 'radio', name: 'candidate', value: c.candidateCode, required: true }),
        avatar(c.name), h('div', {}, h('b', {}, c.name), h('small', {}, (c.party || 'Independent') + ' · ' + c.candidateCode))))),
      h('button', { type: 'submit', class: 'btn btn-primary' }, 'Cast my vote'));
    return h('div', { class: 'ballot' }, head, form);
  });
  $('#ballots').replaceChildren(...(cards.length ? cards
    : [h('div', { class: 'panel' }, emptyState('🗳️', 'No elections for you yet', 'An administrator has to make you eligible for an election.'))]));
}

function renderReceipts() {
  $('#receipts').replaceChildren(...(state.votes.length ? state.votes.map((v) => h('div', { class: 'receipt' },
    h('div', {}, h('b', {}, electionName(v.electionId)), h('span', { class: 'muted' }, ' · ' + v.candidateId)),
    h('span', { class: 'muted tiny' }, new Date(Number(v.timestamp)).toLocaleString()),
    h('div', { class: 'hash' }, 'SHA-256 ' + v.voteHash)))
    : [h('div', { class: 'muted' }, 'Your vote receipts will appear here.')]));
}

async function castVote(event, election) {
  event.preventDefault();
  const code = new FormData(event.target).get('candidate');
  const candidate = election.candidates.find((c) => c.candidateCode === code);
  if (!await confirmBox('Confirm your vote', 'Vote for ' + candidate.name + ' in "' + election.electionName
    + '"? Your vote is final and cannot be changed.', 'Cast vote')) return;
  await run(event.target.querySelector('button[type=submit]'), async () => {
    await api('POST', '/votes', { electionId: election.electionId, voterId: state.user.voterId, candidateId: code });
    await refreshVoter();
  }, 'Your vote has been recorded');
}

// ---------- Dialog forms ----------

function candidateRow() {
  const row = h('div', { class: 'cand-row' },
    h('input', { name: 'code', placeholder: 'Code (e.g. ASHA)', required: true, pattern: '[A-Za-z0-9_-]{1,64}' }),
    h('input', { name: 'name', placeholder: 'Full name', required: true }),
    h('input', { name: 'party', placeholder: 'Party' }),
    h('button', { type: 'button', class: 'icon-btn', title: 'Remove', onclick: () => row.remove() }, '✕'));
  return row;
}

function openElectionDialog() {
  const form = $('#election-form');
  form.reset();
  form.electionDate.value = new Date().toISOString().slice(0, 10);
  $('#candidate-rows').replaceChildren(candidateRow(), candidateRow());
  $('#election-dialog').showModal();
}

function openVoterDialog() {
  $('#voter-form').reset();
  const choosable = state.elections.filter((e) => e.status !== 'CLOSED');
  $('#voter-elections').replaceChildren(...(choosable.length ? choosable.map((e) => h('label', {},
    h('input', { type: 'checkbox', name: 'elections', value: e.electionId }), '#' + e.electionId + ' ' + e.electionName, ' ', pill(e.status)))
    : [h('div', { class: 'muted tiny' }, 'Create an election first.')]));
  $('#voter-dialog').showModal();
}

$('#election-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.target;
  const candidates = [...form.querySelectorAll('.cand-row')].map((row) => ({
    candidateCode: row.querySelector('[name=code]').value.trim(),
    name: row.querySelector('[name=name]').value.trim(),
    party: row.querySelector('[name=party]').value.trim() || null,
  }));
  await run(form.querySelector('[type=submit]'), async () => {
    await api('POST', '/elections', { electionName: form.electionName.value.trim(), electionDate: form.electionDate.value, candidates });
    $('#election-dialog').close();
    await refreshAdmin();
    go('elections');
  }, 'Election created. Open it when you are ready.');
});

$('#voter-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.target;
  const ids = [...form.querySelectorAll('[name=elections]:checked')].map((c) => Number(c.value));
  if (!ids.length) return toast('Choose at least one election.', 'error');
  await run(form.querySelector('[type=submit]'), async () => {
    await api('POST', '/auth/voters', { voterId: form.voterId.value.trim(), password: form.password.value, eligibleElectionIds: ids });
    $('#voter-dialog').close();
    await refreshAdmin();
  }, 'Voter registered');
});

// ---------- Wiring ----------

document.querySelectorAll('.api-base').forEach((el) => { el.textContent = API; });
$('#add-candidate-row').addEventListener('click', () => $('#candidate-rows').append(candidateRow()));
$('#voter-search').addEventListener('input', renderVoters);
$('#logout').addEventListener('click', () => { logout(); toast('Signed out'); });
$('#log-toggle').addEventListener('click', () => $('#log-drawer').classList.toggle('hidden'));
$('#close-log').addEventListener('click', () => $('#log-drawer').classList.add('hidden'));
$('#clear-log').addEventListener('click', () => { $('#log').replaceChildren(); logCount = 0; $('#log-count').textContent = 0; });
document.querySelectorAll('[data-close]').forEach((b) => b.addEventListener('click', () => b.closest('dialog').close()));
document.querySelectorAll('[data-goto]').forEach((b) => b.addEventListener('click', () => go(b.dataset.goto)));
document.querySelectorAll('[data-open]').forEach((b) => b.addEventListener('click', () => {
  if (b.dataset.open === 'election-dialog') openElectionDialog(); else openVoterDialog();
}));

$('#login-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.target;
  await run(form.querySelector('button'), async () => {
    await login(form.voterId.value.trim(), form.password.value);
    form.reset();
  });
});

renderDemoAccounts();
if (state.token) {
  loadSession().catch(() => logout());
}
