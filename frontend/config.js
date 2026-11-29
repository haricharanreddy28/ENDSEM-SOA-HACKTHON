// Where the API Gateway is. Override per browser with ?api=https://your-gateway (remembered),
// e.g. when the backend runs on another machine. Default: the gateway on this computer.
(function () {
  const fromUrl = new URLSearchParams(location.search).get('api');
  if (fromUrl) localStorage.setItem('civicvote.api', fromUrl.replace(/\/+$/, ''));
  window.CIVICVOTE_API = localStorage.getItem('civicvote.api') || 'http://localhost:8000';
})();
