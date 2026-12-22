const { pathToFileURL } = require('node:url');
function isAppPage(raw, index) {
  try { const u = new URL(raw); return u.protocol === 'file:' && u.href === pathToFileURL(index).href; } catch { return false; }
}
function allowedExternal(raw) {
  try {
    const u = new URL(raw);
    if (u.protocol !== 'https:' || u.username || u.password || u.port) return false;
    return u.hostname === 'pakersoft.com' || u.hostname === 'jkusa87-art.github.io' || u.hostname === 'github.com' && u.pathname.startsWith('/jkusa87-art/');
  } catch { return false; }
}
module.exports = { isAppPage, allowedExternal };
