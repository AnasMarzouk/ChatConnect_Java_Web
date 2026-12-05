// Le navigateur communique avec le serveur Java via HTTP.
const $ = id => document.getElementById(id);
let token = '', username = '', polling = false, generation = 0;
async function request(path, method = 'GET', body, session = token) {
    const headers = {};
    if (session) headers['X-Session'] = session;
    if (body !== undefined) headers['Content-Type'] = 'text/plain; charset=utf-8';
    const response = await fetch(path, {method, headers, body, cache:'no-store'});
    const text = await response.text();
    if (!response.ok) { const error = new Error(text); error.status = response.status; throw error; }
    return text;
}
function status(online) {
    $('status').className = online ? 'online' : 'offline';
    $('status').textContent = online ? '● Serveur en ligne' : '● Serveur inaccessible';
}
async function checkStatus() {
    try { await request('/api/status'); status(true); } catch { status(false); }
}
function showLogin(message = '') {
    token = ''; generation++; polling = false;
    $('chatView').hidden = true; $('loginView').hidden = false;
    $('loginError').textContent = message; $('loginButton').disabled = false;
}
$('loginForm').addEventListener('submit', async event => {
    event.preventDefault(); $('loginButton').disabled = true; $('loginError').textContent = '';
    const name = $('username').value.trim(), password = $('password').value;
    try {
        token = await request('/api/login', 'POST', name + '\n' + password, '');
        username = name; generation++; $('password').value = '';
        $('currentUser').textContent = name; $('avatar').textContent = name.charAt(0).toUpperCase();
        $('messages').replaceChildren(); $('chatError').textContent = ''; $('message').value = '';
        $('loginView').hidden = true; $('chatView').hidden = false;
        addNotice('Bienvenue dans le salon ChatConnect.'); $('message').focus(); poll();
    } catch (error) { $('loginError').textContent = error.status ? error.message : 'Démarrez le serveur Java puis réessayez.'; }
    finally { $('loginButton').disabled = false; }
});
function addNotice(text) {
    const p = document.createElement('p'); p.className = 'notice'; p.textContent = text; $('messages').append(p);
}
function display(line) {
    if (line.startsWith('INFO|')) { addNotice(line.slice(5)); return; }
    if (!line.startsWith('MSG|')) return;
    const separator = line.indexOf('|', 4); if (separator < 0) return;
    const author = line.slice(4, separator), content = line.slice(separator + 1);
    const row = document.createElement('div'); row.className = 'message-row' + (author === username ? ' mine' : '');
    const meta = document.createElement('span'); meta.className = 'meta'; meta.textContent = author;
    const bubble = document.createElement('div'); bubble.className = 'bubble'; bubble.textContent = content;
    row.append(meta,bubble); $('messages').append(row);
}
// Récupération périodique des messages réellement reçus par la socket.
async function poll() {
    if (!token || polling) return;
    polling = true; const current = generation;
    try {
        const result = await request('/api/messages');
        if (generation !== current) return;
        if (result) { result.split('\n').forEach(display); $('messages').scrollTop = $('messages').scrollHeight; }
        $('chatError').textContent = ''; status(true);
    } catch (error) {
        if (generation !== current) return;
        if (error.status === 401) showLogin(error.message);
        else { status(false); $('chatError').textContent = 'Connexion interrompue. Nouvelle tentative automatique…'; }
    } finally { if (generation === current) polling = false; }
}
$('sendForm').addEventListener('submit', async event => {
    event.preventDefault(); const text = $('message').value.trim(); if (!token || !text) return;
    const current = generation; $('sendButton').disabled = true;
    try { await request('/api/send','POST',text); if (generation === current) { $('message').value = ''; poll(); } }
    catch (error) { if (generation === current) { if (error.status === 401) showLogin(error.message); else $('chatError').textContent = error.status ? error.message : 'Envoi impossible.'; } }
    finally { $('sendButton').disabled = false; $('message').focus(); }
});
$('logoutButton').addEventListener('click', async () => {
    const old = token; showLogin();
    try { await request('/api/logout','POST',undefined,old); } catch { /* la session expire automatiquement */ }
});
window.addEventListener('pagehide', () => { if (token) fetch('/api/logout',{method:'POST',headers:{'X-Session':token},keepalive:true}).catch(()=>{}); });
checkStatus(); setInterval(checkStatus, 4000); setInterval(poll, 800);
