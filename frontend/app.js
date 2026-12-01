// CivicVote web client: plain JavaScript, talks only to the API Gateway.
const API = window.CIVICVOTE_API || 'http://localhost:8000';
const state = { token: sessionStorage.getItem('civicvote.token'), user: null, elections: [] };

const $ = (selector) => document.querySelector(selector);

/** Builds a DOM element; text is always set with textContent (no HTML injection). */
function h(tag, props = {}, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(props)) {
    if (key === 'class') el.className = value;
    else if (key.startsWith('on')) el.addEventListener(key.slice(2), value);
    else if (value !== undefined && value !== null && value !== false) el.setAttribute(key, value);
  }
  for (const child of children.flat()) {
    if (child === null || child === undefined || child === false) continue;
    el.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  return el;
}

// ---------- API ----------

async function api(method, path, body) {
  const headers = {};
  if (state.token) headers.Authorization = 'Bearer ' + state.token;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  let response;
  try {
    response = await fetch(API + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch (e) {
    logCall(method, path, 0, 'network error: is the gateway running?');
    throw new Error('Cannot reach the API Gateway at ' + API);
  }
  const text = await response.text();
  const data = text ? JSON.parse(text) : null;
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
  return JSON.stringify(data).slice(0, 140);
}

function logCall(method, path, status, detail) {
  const item = h('li', {},
    h('span', { class: 'status s' + String(status)[0] }, status || 'ERR'),
    h('span', { class: 'method' }, method),
    h('span', {}, path),
    h('span', { class: 'detail' }, detail));
  $('#log').prepend(item);
  const count = $('#log').children.length;
  const badge = $('#log-count');
  badge.textContent = count;
  badge.classList.remove('hidden');
}

function toast(message, isError = false) {
  const el = $('#toast');
  el.textContent = message;
  el.className = 'toast' + (isError ? ' error' : '');
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => el.classList.add('hidden'), 4000);
}

/** Runs an action and shows its error, if any, as a toast. */
async function attempt(action, successMessage) {
  try {
    const result = await action();
    if (successMessage) toast(successMessage);
    return result;
  } catch (e) {
    toast(e.message, true);
    return undefined;
  }
}

// ---------- Session ----------

async function login(voterId, password) {
  const result = await api('POST', '/auth/login', { voterId, password });
  state.token = result.token;
  sessionStorage.setItem('civicvote.token', state.token);
  await loadSession();
}

async function loadSession() {
  state.user = await api('GET', '/auth/validate');
  $('#who').textContent = state.user.voterId;
  $('#role').textContent = state.user.role;
  $('#role').className = 'badge ' + state.user.role;
  $('#session').classList.remove('hidden');
  $('#login-view').classList.add('hidden');
  if (state.user.role === 'ADMIN') {
    showTab('elections');
    $('#admin-view').classList.remove('hidden');
    await refreshAdmin();
  } else {
    $('#voter-view').classList.remove('hidden');
    await refreshVoter();
  }
}

function logout() {
  state.token = null;
  state.user = null;
  sessionStorage.removeItem('civicvote.token');
  for (const id of ['#session', '#admin-view', '#voter-view']) $(id).classList.add('hidden');
  $('#login-view').classList.remove('hidden');
}

// ---------- Admin: elections ----------

async function refreshAdmin() {
  state.elections = await api('GET', '/elections');
  renderElections();
  renderElectionSelects();
  await loadVoters();
}

function renderElections() {
  const body = $('#elections-body');
  body.replaceChildren();
  if (!state.elections.length) {
    body.append(h('tr', {}, h('td', { colspan: 6, class: 'muted' }, 'No elections yet. Create one below.')));
  }
  for (const e of state.elections) {
    const actions = [];
    if (e.status === 'PENDING') {
      actions.push(h('button', { onclick: () => changeStatus(e, 'OPEN') }, 'Open'));
      actions.push(h('button', { class: 'danger', onclick: () => deleteElection(e) }, 'Delete'));
    }
    if (e.status === 'OPEN') actions.push(h('button', { onclick: () => changeStatus(e, 'CLOSED') }, 'Close'));
    if (e.status === 'CLOSED') actions.push(h('button', { onclick: () => tally(e) }, 'Tally results'));
    const candidates = e.candidates.map((c) => {
      const removable = e.status === 'PENDING'
        ? h('button', { class: 'secondary', title: 'Remove', onclick: () => removeCandidate(e, c) }, '×') : null;
      return h('div', {}, c.candidateCode + ' – ' + c.name + (c.party ? ' (' + c.party + ')' : ''), ' ', removable);
    });
    body.append(h('tr', {},
      h('td', {}, e.electionId),
      h('td', {}, e.electionName),
      h('td', {}, e.electionDate),
      h('td', {}, h('span', { class: 'badge ' + e.status }, e.status)),
      h('td', {}, candidates.length ? candidates : h('span', { class: 'muted' }, 'none')),
      h('td', {}, actions)));
  }
}

function renderElectionSelects() {
  const pending = state.elections.filter((e) => e.status === 'PENDING');
  $('#candidate-election').replaceChildren(...pending.map((e) =>
    h('option', { value: e.electionId }, '#' + e.electionId + ' ' + e.electionName)));
  const current = $('#results-election').value;
  $('#results-election').replaceChildren(h('option', { value: '' }, 'Choose an election'),
    ...state.elections.map((e) => h('option', { value: e.electionId }, '#' + e.electionId + ' ' + e.electionName + ' (' + e.status + ')')));
  if (current) $('#results-election').value = current;
}

async function changeStatus(election, status) {
  await attempt(async () => {
    await api('PUT', '/elections/' + election.electionId,
      { electionName: election.electionName, electionDate: election.electionDate, status });
    await refreshAdmin();
  }, 'Election #' + election.electionId + ' is now ' + status);
}

async function deleteElection(election) {
  if (!confirm('Delete election "' + election.electionName + '"?')) return;
  await attempt(async () => {
    await api('DELETE', '/elections/' + election.electionId);
    await refreshAdmin();
  }, 'Election deleted');
}

async function removeCandidate(election, candidate) {
  await attempt(async () => {
    await api('DELETE', '/elections/' + election.electionId + '/candidates/' + candidate.candidateId);
    await refreshAdmin();
  }, 'Candidate removed');
}

async function tally(election) {
  await attempt(async () => {
    await api('POST', '/results/election/' + election.electionId + '/tally');
    showTab('results');
    $('#results-election').value = election.electionId;
    await showAdminResults();
  }, 'Results published for election #' + election.electionId);
}

function parseCandidates(text) {
  return text.split('\n').map((line) => line.trim()).filter(Boolean).map((line) => {
    const [candidateCode, name, party] = line.split(',').map((part) => part.trim());
    return { candidateCode, name: name || candidateCode, party: party || null };
  });
}

// ---------- Admin: voters ----------

async function loadVoters() {
  const voters = await api('GET', '/auth/voters');
  const body = $('#voters-body');
  body.replaceChildren();
  if (!voters.length) body.append(h('tr', {}, h('td', { colspan: 4, class: 'muted' }, 'No voters yet.')));
  for (const v of voters) {
    body.append(h('tr', {},
      h('td', {}, v.voterId),
      h('td', {}, v.eligibleElectionIds.join(', ')),
      h('td', {}, v.enabled ? 'active' : 'disabled'),
      h('td', {},
        h('button', { class: 'secondary', onclick: () => setVoterEnabled(v, !v.enabled) }, v.enabled ? 'Disable' : 'Enable'),
        h('button', { class: 'danger', onclick: () => deleteVoter(v) }, 'Delete'))));
  }
}

async function setVoterEnabled(voter, enabled) {
  await attempt(async () => {
    await api('PUT', '/auth/voters/' + encodeURIComponent(voter.voterId), { enabled });
    await loadVoters();
  }, voter.voterId + (enabled ? ' enabled' : ' disabled'));
}

async function deleteVoter(voter) {
  if (!confirm('Delete voter ' + voter.voterId + '?')) return;
  await attempt(async () => {
    await api('DELETE', '/auth/voters/' + encodeURIComponent(voter.voterId));
    await loadVoters();
  }, 'Voter deleted');
}

// ---------- Results ----------

function resultsTable(results) {
  if (!results.length) return h('p', { class: 'muted' }, 'No results published yet.');
  const top = Math.max(...results.map((r) => r.voteCount), 1);
  const total = results.reduce((sum, r) => sum + r.voteCount, 0);
  return h('table', {},
    h('thead', {}, h('tr', {}, h('th', {}, 'Candidate'), h('th', {}, 'Votes'), h('th', { style: 'width:40%' }, ''), h('th', {}, 'Certificate'))),
    h('tbody', {}, results.map((r, i) => h('tr', { class: i === 0 && r.voteCount > 0 ? 'winner' : '' },
      h('td', {}, (i === 0 && r.voteCount > 0 ? '🏆 ' : '') + r.candidateName + ' (' + r.candidateId + ')'),
      h('td', {}, r.voteCount + (total ? ' (' + Math.round(100 * r.voteCount / total) + '%)' : '')),
      h('td', {}, h('div', { class: 'bar', style: 'width:' + (100 * r.voteCount / top) + '%' })),
      h('td', { class: 'hash' }, r.auditCertificate)))));
}

async function showAdminResults() {
  const id = $('#results-election').value;
  if (!id) return $('#results-admin').replaceChildren();
  const results = await attempt(() => api('GET', '/results/election/' + id));
  if (results) $('#results-admin').replaceChildren(resultsTable(results));
}

// ---------- Voter ----------

async function refreshVoter() {
  const votes = await api('GET', '/votes/voter/' + encodeURIComponent(state.user.voterId));
  const votedIn = new Map(votes.map((v) => [v.electionId, v]));
  const ballots = $('#ballots');
  ballots.replaceChildren();
  for (const id of state.user.eligibleElectionIds || []) {
    let election;
    try {
      election = await api('GET', '/elections/' + id);
    } catch (e) {
      ballots.append(h('div', { class: 'ballot muted' }, 'Election #' + id + ': ' + e.message));
      continue;
    }
    ballots.append(await ballotFor(election, votedIn.get(election.electionId)));
  }
  $('#my-votes').replaceChildren(...(votes.length ? votes.map((v) => h('tr', {},
    h('td', {}, '#' + v.electionId),
    h('td', {}, v.candidateId),
    h('td', {}, new Date(Number(v.timestamp)).toLocaleString()),
    h('td', { class: 'hash' }, v.voteHash))) : [h('tr', {}, h('td', { colspan: 4, class: 'muted' }, 'You have not voted yet.'))]));
}

async function ballotFor(election, existingVote) {
  const box = h('div', { class: 'ballot' },
    h('h4', {}, election.electionName + ' ', h('span', { class: 'badge ' + election.status }, election.status)),
    h('div', { class: 'muted small' }, 'Election #' + election.electionId + ' · ' + election.electionDate));
  if (election.status === 'PENDING') {
    box.append(h('p', { class: 'muted' }, 'Voting has not opened yet.'));
  } else if (election.status === 'OPEN' && existingVote) {
    box.append(h('p', {}, '✅ Your vote for ' + existingVote.candidateId + ' is recorded.'));
  } else if (election.status === 'OPEN') {
    const form = h('form', { onsubmit: (event) => castVote(event, election) },
      election.candidates.map((c, i) => h('label', {},
        h('input', { type: 'radio', name: 'candidate', value: c.candidateCode, required: i === 0 ? 'required' : null }),
        c.name + (c.party ? ' – ' + c.party : '') + ' (' + c.candidateCode + ')')),
      h('button', { type: 'submit' }, 'Cast vote'));
    box.append(form);
  } else {
    const results = await attempt(() => api('GET', '/results/election/' + election.electionId));
    box.append(results && results.length ? resultsTable(results) : h('p', { class: 'muted' }, 'Voting closed. Results not published yet.'));
  }
  return box;
}

async function castVote(event, election) {
  event.preventDefault();
  const candidateId = new FormData(event.target).get('candidate');
  await attempt(async () => {
    await api('POST', '/votes', { electionId: election.electionId, voterId: state.user.voterId, candidateId });
    await refreshVoter();
  }, 'Vote recorded');
}

// ---------- Demo accounts ----------

const DEMO_ACCOUNTS = [
  { id: 'demo-admin', password: '4bbe8e91ff0c311b87a5c94a301fac72', label: 'Admin', role: 'ADMIN', initials: 'A', color: '#2f5bea', desc: 'Create elections, manage voters, publish results' },
  { id: 'voter1', password: 'VoterDemo123!', label: 'Voter 1', role: 'VOTER', initials: 'V1', color: '#1a8f55', desc: 'Cast a vote' },
  { id: 'voter2', password: 'VoterDemo123!', label: 'Voter 2', role: 'VOTER', initials: 'V2', color: '#1a8f55', desc: 'Cast a vote' },
  { id: 'voter3', password: 'VoterDemo123!', label: 'Voter 3', role: 'VOTER', initials: 'V3', color: '#b7791f', desc: 'Cast a vote' },
];

function renderDemoAccounts() {
  const admin = DEMO_ACCOUNTS[0];
  const voters = DEMO_ACCOUNTS.slice(1);
  $('#demo-accounts').replaceChildren(
    h('div', { class: 'demo-divider' }, 'or try a demo account'),
    h('div', { class: 'demo-grid' },
      demoTile(admin, true),
      h('div', { class: 'demo-grid', style: 'grid-template-columns:repeat(3,1fr)' }, ...voters.map((v) => demoTile(v, false)))),
    h('p', { class: 'demo-note' }, 'Demo accounts run against this machine’s own services. If a demo login fails, make sure the backend is running.'));
}

function demoTile(acc, wide) {
  return h('button', { type: 'button', class: 'demo-tile', onclick: () => demoLogin(acc) },
    h('span', { class: 'avatar', style: 'background:' + acc.color }, acc.initials),
    h('span', {},
      h('span', {}, h('span', { class: 'demo-name' }, acc.label), h('span', { class: 'demo-role ' + acc.role }, '● ' + acc.role)),
      h('div', { class: 'demo-desc' }, acc.desc)));
}

async function demoLogin(acc) {
  await attempt(() => login(acc.id, acc.password));
}

// ---------- Wiring ----------

function showTab(name) {
  document.querySelectorAll('.tabs button').forEach((b) => b.classList.toggle('active', b.dataset.tab === name));
  document.querySelectorAll('.tab').forEach((t) => t.classList.toggle('hidden', t.id !== 'tab-' + name));
}

$('#api-base').textContent = API;
$('#api-base-2').textContent = API;
$('#clear-log').addEventListener('click', () => {
  $('#log').replaceChildren();
  $('#log-count').classList.add('hidden');
});
$('#log-fab').addEventListener('click', () => $('#log-panel').classList.toggle('hidden'));
$('#logout').addEventListener('click', logout);
renderDemoAccounts();
document.querySelectorAll('.tabs button').forEach((b) => b.addEventListener('click', () => showTab(b.dataset.tab)));
$('#results-election').addEventListener('change', showAdminResults);

$('#login-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = new FormData(event.target);
  await attempt(async () => {
    await login(form.get('voterId').trim(), form.get('password'));
    event.target.reset();
  });
});

$('#election-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = new FormData(event.target);
  await attempt(async () => {
    await api('POST', '/elections', {
      electionName: form.get('electionName').trim(),
      electionDate: form.get('electionDate'),
      candidates: parseCandidates(form.get('candidates')),
    });
    event.target.reset();
    await refreshAdmin();
  }, 'Election created (PENDING)');
});

$('#candidate-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = new FormData(event.target);
  await attempt(async () => {
    await api('POST', '/elections/' + form.get('electionId') + '/candidates', {
      candidateCode: form.get('candidateCode').trim(), name: form.get('name').trim(), party: form.get('party').trim() || null,
    });
    event.target.reset();
    await refreshAdmin();
  }, 'Candidate added');
});

$('#voter-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = new FormData(event.target);
  const ids = form.get('eligibleElectionIds').split(',').map((s) => Number(s.trim())).filter(Boolean);
  await attempt(async () => {
    await api('POST', '/auth/voters', { voterId: form.get('voterId').trim(), password: form.get('password'), eligibleElectionIds: ids });
    event.target.reset();
    await loadVoters();
  }, 'Voter registered');
});

if (state.token) {
  loadSession().catch(() => logout());
}
