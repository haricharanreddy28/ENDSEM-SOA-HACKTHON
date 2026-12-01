// Where the API Gateway is. Override per browser with ?api=https://your-gateway (remembered),
// e.g. when the backend runs on another machine. Default: the gateway on this computer.
(function () {
  const fromUrl = new URLSearchParams(location.search).get('api');
  if (fromUrl) localStorage.setItem('civicvote.api', fromUrl.replace(/\/+$/, ''));
  window.CIVICVOTE_API = localStorage.getItem('civicvote.api') || 'http://localhost:8000';
})();

// Public demo accounts created by scripts/seed-demo.sh. These passwords are intentionally
// public: they exist only for trying the app and are separate from the real administrator.
window.CIVICVOTE_DEMO_ACCOUNTS = [
  { id: 'demo.admin', password: 'DemoAdmin-2026', role: 'ADMIN', label: 'Admin',
    hint: 'Create elections, manage voters, publish results' },
  { id: 'demo.voter1', password: 'DemoVoter-2026', role: 'VOTER', label: 'Voter 1', hint: 'Cast a vote' },
  { id: 'demo.voter2', password: 'DemoVoter-2026', role: 'VOTER', label: 'Voter 2', hint: 'Cast a vote' },
  { id: 'demo.voter3', password: 'DemoVoter-2026', role: 'VOTER', label: 'Voter 3', hint: 'Cast a vote' },
];
