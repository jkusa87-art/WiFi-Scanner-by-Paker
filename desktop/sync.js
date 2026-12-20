// Kopiuje wspólne pliki (../shared) do app/, żeby trafiły do paczki.
const fs = require('fs'), path = require('path');
const src = path.join(__dirname, '..', 'shared'), dst = path.join(__dirname, 'app');
fs.mkdirSync(dst, { recursive: true });
for (const f of ['parsers.js', 'oui.js', 'app.js', 'style.css', 'i18n.js', 'paker-theme.js', 'paker-settings-sdk.js', 'settings-profile-ui.js', 'settings-profile.css', 'paker-ads.js', 'icon.png']) fs.copyFileSync(path.join(src, f), path.join(dst, f));
console.log('Zsynchronizowano pliki wspólne.');
