'use strict';
const $ = (id) => document.getElementById(id);
const video = $('v'), ink = $('ink');

// Textes : anglais, français, espagnol, portugais. La page suit la langue du navigateur.
const LANGS = ['en', 'fr', 'es', 'pt'], TEXTS = {
  connecting: ["Connecting to the phone", "Connexion au téléphone", "Conectando con el teléfono", "Conectando ao celular"],
  moment: ["One moment.", "Un instant.", "Un momento.", "Um momento."],
  again: ["Ask again", "Demander à nouveau", "Volver a pedir", "Pedir de novo"],
  local: ["The video stays on your local network. It never goes over the internet.", "La vidéo reste sur votre réseau local. Elle ne passe pas par internet.", "El vídeo se queda en tu red local. No pasa por internet.", "O vídeo fica na sua rede local. Ele não passa pela internet."],
  live: ["Live", "En direct", "En directo", "Ao vivo"],
  paused: ["Paused", "En pause", "En pausa", "Em pausa"],
  hidden: ["Screen hidden", "Écran masqué", "Pantalla oculta", "Tela oculta"],
  locked: ["Phone locked", "Téléphone verrouillé", "Teléfono bloqueado", "Celular bloqueado"],
  time: ["Duration", "Durée", "Duración", "Duração"],
  size: ["Picture", "Image", "Imagen", "Imagem"],
  lag: ["Playback delay", "Retard de lecture", "Retraso", "Atraso"],
  wait: ["Waiting", "En attente", "En espera", "Aguardando"],
  measuring: ["Measuring", "Mesure en cours", "Midiendo", "Medindo"],
  coming: ["The picture is coming", "L’image arrive", "La imagen está llegando", "A imagem está chegando"],
  cover_hidden: ["The phone is hiding its screen", "Écran masqué par le téléphone", "El teléfono oculta su pantalla", "O celular está ocultando a tela"],
  cover_locked: ["Phone locked. Unlock it, then accept the sharing request it shows.", "Téléphone verrouillé. Déverrouillez-le, puis acceptez la demande de partage qui s’y affiche.", "Teléfono bloqueado. Desbloquéalo y acepta la solicitud que aparece.", "Celular bloqueado. Desbloqueie-o e aceite o pedido que aparece."],
  sound_turn_on: ["Turn on sound", "Activer le son", "Activar el sonido", "Ativar o som"],
  sound_on: ["Sound on", "Son activé", "Sonido activado", "Som ativado"],
  sound_no: ["Continue without sound", "Continuer sans le son", "Seguir sin sonido", "Continuar sem som"],
  sound_none: ["The phone isn’t sending sound.", "Le téléphone n’envoie pas de son.", "El teléfono no envía sonido.", "O celular não está enviando som."],
  full: ["Full screen", "Plein écran", "Pantalla completa", "Tela cheia"],
  turn: ["Rotate", "Pivoter", "Girar", "Girar"],
  shot: ["Save a picture", "Capturer l’image", "Capturar la imagen", "Capturar a imagem"],
  pen: ["Draw", "Annoter", "Dibujar", "Desenhar"],
  wipe: ["Erase drawing", "Effacer les traits", "Borrar el dibujo", "Apagar o desenho"],
  quit: ["Leave", "Quitter", "Salir", "Sair"],
  confirm: ["Confirm on your phone", "Confirmez sur votre téléphone", "Confirma en tu teléfono", "Confirme no seu celular"],
  confirm_text: ["Check that {phone} also shows the number {n}, then tap Allow.", "Vérifiez que {phone} affiche aussi le nombre {n}, puis touchez Autoriser.", "Comprueba que {phone} también muestra el número {n} y toca Permitir.", "Confira se {phone} também mostra o número {n} e toque em Permitir."],
  old: ["Browser not supported", "Navigateur non compatible", "Navegador no compatible", "Navegador não compatível"],
  old_text: ["Open this address in a recent version of Chrome, Edge, Firefox or Safari.", "Ouvrez cette adresse dans une version récente de Chrome, Edge, Firefox ou Safari.", "Abre esta dirección en una versión reciente de Chrome, Edge, Firefox o Safari.", "Abra este endereço em uma versão recente do Chrome, Edge, Firefox ou Safari."],
  lost: ["Connection lost", "Connexion perdue", "Conexión perdida", "Conexão perdida"],
  lost_text: ["Trying again in {n} s. Keep both devices on the same Wi-Fi. If the address has changed, type the one shown on the phone.", "Nouvel essai dans {n} s. Gardez les deux appareils sur le même Wi-Fi. Si l’adresse a changé, tapez celle qu’affiche le téléphone.", "Nuevo intento en {n} s. Mantén ambos dispositivos en la misma red Wi-Fi. Si la dirección cambió, escribe la que muestra el teléfono.", "Nova tentativa em {n} s. Mantenha os dois aparelhos no mesmo Wi-Fi. Se o endereço mudou, digite o que aparece no celular."],
  retry: ["Try now", "Réessayer maintenant", "Reintentar ahora", "Tentar agora"],
  left: ["You left the share", "Vous avez quitté le partage", "Has salido", "Você saiu do compartilhamento"],
  left_text: ["The phone no longer sends anything to this computer.", "Le téléphone n’envoie plus rien à cet ordinateur.", "El teléfono ya no envía nada a este ordenador.", "O celular não envia mais nada a este computador."],
  end: ["Sharing ended", "Partage terminé", "El teléfono dejó de compartir", "Compartilhamento encerrado"],
  end_text: ["The phone stopped sharing. You can close this tab.", "Le téléphone a arrêté le partage. Vous pouvez fermer cet onglet.", "Puedes cerrar esta pestaña.", "O celular parou de compartilhar. Você pode fechar esta aba."],
  stopped: ["Sharing stopped", "Partage arrêté", "Pantalla detenida", "Compartilhamento interrompido"],
  stopped_text: ["The phone stayed locked too long. Start sharing again from the phone.", "Le téléphone est resté verrouillé trop longtemps. Relancez le partage depuis le téléphone.", "El teléfono estuvo bloqueado demasiado tiempo. Vuelve a compartir desde el teléfono.", "O celular ficou bloqueado por muito tempo. Compartilhe de novo pelo celular."],
  denied: ["Request refused", "Demande refusée", "Solicitud rechazada", "Pedido recusado"],
  denied_text: ["The phone’s owner did not accept this computer.", "Le propriétaire du téléphone n’a pas accepté cet ordinateur.", "El dueño del teléfono no aceptó este ordenador.", "O dono do celular não aceitou este computador."],
  timeout: ["No answer", "Pas de réponse", "Sin respuesta", "Sem resposta"],
  timeout_text: ["Nobody answered on the phone.", "Personne n’a répondu sur le téléphone.", "Nadie respondió en el teléfono.", "Ninguém respondeu no celular."],
  busy: ["Another request is pending", "Une autre demande est en cours", "Hay otra solicitud en curso", "Há outro pedido em andamento"],
  busy_text: ["Wait until it is handled on the phone, then try again.", "Attendez qu’elle soit traitée sur le téléphone, puis réessayez.", "Espera a que se atienda en el teléfono y vuelve a intentarlo.", "Espere ele ser atendido no celular e tente de novo."],
  three: ["Already three computers", "Déjà trois ordinateurs", "Ya hay tres ordenadores", "Já há três computadores"],
  three_text: ["One computer must leave to make room for you.", "Un ordinateur doit quitter le partage pour vous laisser la place.", "Un ordenador debe salir para dejarte sitio.", "Um computador precisa sair para abrir espaço."],
  blocked: ["Computer blocked", "Ordinateur bloqué", "Ordenador bloqueado", "Computador bloqueado"],
  blocked_text: ["Too many refused requests. Start sharing again from the phone.", "Trop de demandes refusées. Relancez le partage depuis le téléphone.", "Demasiadas solicitudes rechazadas. Vuelve a compartir desde el teléfono.", "Muitos pedidos recusados. Compartilhe de novo pelo celular."],
};
const lang = (navigator.languages || [navigator.language]).map((l) => l.slice(0, 2).toLowerCase()).find((l) => LANGS.includes(l)) || 'en';
const T = (key, values = {}) => TEXTS[key][LANGS.indexOf(lang)].replace(/\{(\w+)\}/g, (_, k) => values[k]);
document.documentElement.lang = lang;
for (const e of document.querySelectorAll('[data-t]')) e.textContent = T(e.dataset.t);

// ------------------------------------------------------------------ MP4 fragmenté
// Le téléphone envoie du H.264 brut. On l'emballe en MP4 pour Media Source Extensions,
// qui fonctionne en HTTP local, contrairement à WebCodecs.
const u32 = (n) => [n >>> 24 & 255, n >>> 16 & 255, n >>> 8 & 255, n & 255];
const u16 = (n) => [n >> 8 & 255, n & 255];
const z = (n) => new Array(n).fill(0);
const str = (s) => [...s].map((c) => c.charCodeAt(0));
const box = (t, ...p) => { const b = p.flat(); return [...u32(b.length + 8), ...str(t), ...b]; };
const SCALE = 1000000;
const MATRIX = [...u32(65536), ...z(12), ...u32(65536), ...z(12), ...u32(0x40000000)];

function nals(d) {
  const out = []; let start = -1, i = 0;
  while (i + 2 < d.length) {
    if (d[i + 2] > 1) i += 3;
    else if (d[i] === 0 && d[i + 1] === 0 && d[i + 2] === 1) {
      if (start >= 0) out.push(d.subarray(start, i > start && d[i - 1] === 0 ? i - 1 : i));
      start = i + 3; i += 3;
    } else i++;
  }
  if (start >= 0) out.push(d.subarray(start));
  return out.filter((n) => n.length);
}
function initSegment(sps, pps, w, h) {
  const avcC = box('avcC', [1, sps[1], sps[2], sps[3], 255, 225, ...u16(sps.length)], [...sps], [1, ...u16(pps.length)], [...pps]);
  const avc1 = box('avc1', z(6), u16(1), z(16), u16(w), u16(h), u32(0x480000), u32(0x480000), z(4), u16(1), z(32), u16(24), [255, 255], avcC);
  const stbl = box('stbl', box('stsd', u32(0), u32(1), avc1), box('stts', z(8)), box('stsc', z(8)), box('stsz', z(12)), box('stco', z(8)));
  const minf = box('minf', box('vmhd', u32(1), z(8)), box('dinf', box('dref', u32(0), u32(1), box('url ', u32(1)))), stbl);
  const mdia = box('mdia', box('mdhd', z(12), u32(SCALE), z(4), u16(0x55c4), z(2)), box('hdlr', z(8), str('vide'), z(12), str('Reflet'), z(1)), minf);
  const tkhd = box('tkhd', u32(3), z(8), u32(1), z(4), z(4), z(8), z(8), MATRIX, u32(w * 65536), u32(h * 65536));
  const mvhd = box('mvhd', z(12), u32(SCALE), z(4), u32(65536), u16(256), z(10), MATRIX, z(24), u32(2));
  const trex = box('trex', u32(0), u32(1), u32(1), z(12));
  return new Uint8Array([...box('ftyp', str('isom'), u32(512), str('isomiso6avc1mp41')), ...box('moov', mvhd, box('trak', tkhd, mdia), box('mvex', trex))]);
}
function fragment(seq, time, dur, size, key) {
  const tfdt = box('tfdt', [1, 0, 0, 0], u32(Math.floor(time / 4294967296)), u32(time >>> 0));
  const tfhd = box('tfhd', u32(0x20000), u32(1));
  const trun = (off) => box('trun', u32(0x701), u32(1), u32(off), u32(dur), u32(size), u32(key ? 0x2000000 : 0x1010000));
  const moof = (off) => box('moof', box('mfhd', u32(0), u32(seq)), box('traf', tfhd, tfdt, trun(off)));
  return [...moof(moof(0).length + 8), ...u32(size + 8), ...str('mdat')];
}
function spsSize(sps) {
  const b = []; for (let i = 1; i < sps.length; i++) { if (i > 2 && sps[i] === 3 && !sps[i - 1] && !sps[i - 2]) continue; b.push(sps[i]); }
  let p = 0; const bit = () => { const v = b[p >> 3] >> (7 - (p & 7)) & 1; p++; return v; };
  const bits = (n) => { let v = 0; while (n--) v = v * 2 + bit(); return v; };
  const ue = () => { let n = 0; while (!bit() && n < 32) n++; return 2 ** n - 1 + bits(n); };
  const se = () => { const v = ue(); return v & 1 ? (v + 1) / 2 : -v / 2; };
  const profile = bits(8); bits(16); ue();
  let chroma = 1;
  if ([100, 110, 122, 244, 44, 83, 86, 118, 128].includes(profile)) {
    chroma = ue(); if (chroma === 3) bit(); ue(); ue(); bit();
    if (bit()) for (let i = 0; i < (chroma === 3 ? 12 : 8); i++) if (bit()) { let last = 8, next = 8; for (let j = 0; j < (i < 6 ? 16 : 64); j++) { if (next) next = (last + se() + 256) % 256; last = next || last; } }
  }
  ue(); const poc = ue();
  if (poc === 0) ue(); else if (poc === 1) { bit(); se(); se(); for (let n = ue(); n--;) se(); }
  ue(); bit();
  const mw = ue() + 1, mh = ue() + 1, frameOnly = bit(); if (!frameOnly) bit(); bit();
  let l = 0, r = 0, t = 0, bo = 0; if (bit()) { l = ue(); r = ue(); t = ue(); bo = ue(); }
  const cx = chroma === 1 || chroma === 2 ? 2 : 1, cy = (chroma === 1 ? 2 : 1) * (2 - frameOnly);
  return [mw * 16 - (l + r) * cx, (2 - frameOnly) * mh * 16 - (t + bo) * cy];
}

// ------------------------------------------------------------------ lecture
let ms, sb, queue = [], seq = 1, clock = 0, lastPts = null, ready = false, dims = [9, 16];
const HOLD = 120000; // durée annoncée d'une image, en µs

function openVideo(cfg) {
  const all = nals(cfg), sps = all.find((n) => (n[0] & 31) === 7), pps = all.find((n) => (n[0] & 31) === 8);
  if (!sps || !pps) return;
  dims = spsSize(sps); fit(); clearInk();
  $('size').textContent = dims[0] + ' × ' + dims[1];
  const type = 'video/mp4; codecs="avc1.' + [...sps.subarray(1, 4)].map((x) => x.toString(16).padStart(2, '0')).join('') + '"';
  const MS = window.MediaSource || window.ManagedMediaSource;
  if (!MS || !MS.isTypeSupported(type)) { quiet = true; ws && ws.close(); return say('bad', '!', T('old'), T('old_text')); }
  queue = [initSegment(sps, pps, dims[0], dims[1])]; clock = 0; lastPts = null; ready = false;
  const mine = ms = new MS(); sb = null;
  if (!window.MediaSource) video.disableRemotePlayback = true;
  if (video.src) URL.revokeObjectURL(video.src);
  video.src = URL.createObjectURL(ms);
  ms.addEventListener('sourceopen', () => {
    if (mine !== ms || sb) return;
    sb = ms.addSourceBuffer(type); sb.addEventListener('updateend', pump); pump();
  });
}
function frame(key, pts, data) {
  if (!ms || (!ready && !key)) return;
  ready = true;
  // Écran immobile : le téléphone n'envoie rien. On resserre la ligne de temps
  // pour que la lecture reprenne sans trou.
  if (lastPts !== null) clock += Math.max(1000, Math.min(100000, pts - lastPts));
  lastPts = pts;
  const list = nals(data).filter((n) => { const t = n[0] & 31; return t === 1 || t === 5 || t === 6; });
  const size = list.reduce((a, n) => a + 4 + n.length, 0);
  const head = fragment(seq++, clock, HOLD, size, key), out = new Uint8Array(head.length + size);
  out.set(head); let o = head.length;
  for (const n of list) { out.set(u32(n.length), o); out.set(n, o + 4); o += 4 + n.length; }
  queue.push(out); pump();
}
function pump() {
  if (!sb || sb.updating || ms.readyState !== 'open') return;
  try {
    if (queue.length) {
      const n = queue.reduce((a, b) => a + b.length, 0), all = new Uint8Array(n); let o = 0;
      for (const q of queue) { all.set(q, o); o += q.length; }
      queue = []; sb.appendBuffer(all);
    } else if (sb.buffered.length && video.currentTime - sb.buffered.start(0) > 12) sb.remove(0, video.currentTime - 6);
  } catch (e) { needKey(); }
}
function needKey() { ready = false; if (ws && ws.readyState === 1) ws.send('key'); }
let lagShown = 0;
setInterval(() => {
  if (!sb || !sb.buffered.length) return;
  const end = sb.buffered.end(sb.buffered.length - 1), last = end - HOLD / 1e6, late = last - video.currentTime;
  if (late > 0.5 || video.currentTime < sb.buffered.start(0)) video.currentTime = Math.max(sb.buffered.start(0), last - 0.02);
  else video.playbackRate = late > 0.12 ? 1.15 : 1;
  if (video.paused) video.play().catch(() => {});
  if (Date.now() - lagShown > 1000) { lagShown = Date.now(); $('lag').textContent = Math.max(0, Math.round(late * 1000)) + ' ms'; }
}, 100);
video.addEventListener('error', () => { if (ws && ws.readyState === 1) { quiet = false; ws.close(); } });
// En arrière-plan, le navigateur ralentit les minuteries : on se recale au retour.
document.addEventListener('visibilitychange', () => { if (!document.hidden && sb && sb.buffered.length) video.currentTime = Math.max(0, sb.buffered.end(sb.buffered.length - 1) - 0.14); });

// ------------------------------------------------------------------ son
let audio = null, gain, playAt = 0, soundOn = false;
function pcm(d) {
  if (!soundOn || !audio || audio.state !== 'running') return;
  const n = d.byteLength >> 2, dv = new DataView(d.buffer, d.byteOffset, n * 4), b = audio.createBuffer(2, n, 48000);
  const l = b.getChannelData(0), r = b.getChannelData(1);
  for (let i = 0; i < n; i++) { l[i] = dv.getInt16(i * 4, true) / 32768; r[i] = dv.getInt16(i * 4 + 2, true) / 32768; }
  if (playAt < audio.currentTime + 0.02) playAt = audio.currentTime + 0.08;
  if (playAt > audio.currentTime + 0.4) return;
  const s = audio.createBufferSource(); s.buffer = b; s.connect(gain); s.start(playAt); playAt += n / 48000;
}
let asked = false;
/** Le téléphone coupe son haut-parleur tant que cet ordinateur joue le son. */
function tellSound() { if (ws && ws.readyState === 1) ws.send('snd|' + (soundOn ? 1 : 0)); }
function askSound(can) { $('snd').hidden = !can; $('nosnd').hidden = can; $('ask').hidden = !can || asked; }
$('askno').onclick = () => { asked = true; $('ask').hidden = true; };
// Le navigateur n'autorise le son qu'après un clic.
$('snd').onclick = $('askon').onclick = () => {
  asked = true; $('ask').hidden = true;
  if (!audio) { audio = new (window.AudioContext || window.webkitAudioContext)({ sampleRate: 48000 }); gain = audio.createGain(); gain.connect(audio.destination); }
  audio.resume(); soundOn = !soundOn; gain.gain.value = soundOn ? 1 : 0; tellSound();
  $('snd').setAttribute('aria-pressed', soundOn); $('snd').lastElementChild.textContent = T(soundOn ? 'sound_on' : 'sound_turn_on');
};

// ------------------------------------------------------------------ connexion
const hex = () => [...crypto.getRandomValues(new Uint8Array(16))].map((x) => x.toString(16).padStart(2, '0')).join('');
const keep = (s, k, v) => { try { if (v !== undefined) s.setItem(k, v); return s.getItem(k); } catch (e) { return null; } };
// Le port change à chaque partage : un cookie reste lisible d'un port à l'autre, pas localStorage.
const saved = /(?:^|; )reflet-id=([0-9a-f]{32})/.exec(document.cookie), id = saved ? saved[1] : hex();
document.cookie = 'reflet-id=' + id + '; Max-Age=34560000; Path=/; SameSite=Strict';
let token = keep(sessionStorage, 'reflet-token') || '', ws = null, quiet = false, tries = 0, began = 0, timer, heard = 0;

function say(cls, art, title, text, again) {
  $('live').hidden = true; $('msg').hidden = false;
  if (document.fullscreenElement) document.exitFullscreen();
  $('scene').className = cls; $('art').hidden = art === ''; $('art').textContent = art; $('title').textContent = title; $('text').textContent = text;
  $('again').hidden = !again; if (again) $('again').textContent = again;
}
function forget() { token = ''; keep(sessionStorage, 'reflet-token', ''); began = 0; }
const ENDS = {
  end: ['off', '', T('end'), T('end_text')],
  locked: ['off', '', T('stopped'), T('stopped_text')],
  denied: ['off', '×', T('denied'), T('denied_text')],
  timeout: ['off', '…', T('timeout'), T('timeout_text')],
  busy: ['off', '…', T('busy'), T('busy_text')],
  full: ['off', '3', T('three'), T('three_text')],
  blocked: ['bad', '×', T('blocked'), T('blocked_text')],
};
let cover = 'coming';
function setCover(key) { cover = key; $('cover').hidden = false; $('cover').textContent = T(key); }
function connect() {
  clearTimeout(timer); quiet = false;
  const w = ws = new WebSocket('ws://' + location.host + '/ws'); w.binaryType = 'arraybuffer'; heard = Date.now();
  w.onopen = () => w.send('hello|' + id + '|' + token);
  w.onmessage = (e) => {
    if (w !== ws) return;
    heard = Date.now();
    if (typeof e.data !== 'string') {
      const d = new Uint8Array(e.data), dv = new DataView(e.data), pts = dv.getUint32(1) * 4294967296 + dv.getUint32(5), body = d.subarray(9);
      if (d[0] === 0) openVideo(body); else if (d[0] === 3) pcm(body); else { frame(d[0] === 1, pts, body); if (!held) $('cover').hidden = true; }
      return;
    }
    const m = JSON.parse(e.data);
    if (m.t === 'wait') { tries = 0; say('', m.n, T('confirm'), T('confirm_text', m)); }
    else if (m.t === 'ok') {
      tries = 0; token = m.token; keep(sessionStorage, 'reflet-token', token); began = began || Date.now();
      $('phone').textContent = m.phone; $('msg').hidden = true; $('live').hidden = false; setCover('coming'); fit(); if (soundOn) tellSound();
    } else if (m.t === 'state') state(m);
    else if (ENDS[m.t]) { quiet = true; if (m.t !== 'full' && m.t !== 'busy') forget(); say(...ENDS[m.t], T('again')); }
  };
  w.onclose = () => {
    if (w !== ws || quiet) return;
    const wait = Math.min(5, 1 + tries++);
    say('bad', '!', T('lost'), T('lost_text', { n: wait }), T('retry'));
    timer = setTimeout(connect, wait * 1000);
  };
}
// Un aller-retour régulier détecte vite un Wi-Fi coupé.
setInterval(() => { if (ws && ws.readyState === 1) ws.send('ping'); }, 3000);
let held = false;
function state(m) {
  held = m.hidden; if (m.locked) $('ask').hidden = true; else askSound(m.sound);
  const s = $('status'); s.textContent = T(m.locked ? 'locked' : m.hidden ? 'hidden' : m.paused ? 'paused' : 'live'); s.classList.toggle('still', m.hidden || m.paused);
  if (m.locked) setCover('cover_locked');
  else if (m.hidden) setCover('cover_hidden');
  else if (cover !== 'coming' && cover !== 'paused') { const shown = !$('cover').hidden; setCover(m.paused ? 'paused' : 'coming'); $('cover').hidden = !shown; }
}
$('again').onclick = connect;
$('quit').onclick = () => { quiet = true; ws.close(); forget(); say('off', '', T('left'), T('left_text'), T('again')); };
setInterval(() => { if (began) { const s = Math.floor((Date.now() - began) / 1000); $('time').textContent = [...(s >= 3600 ? [Math.floor(s / 3600)] : []), Math.floor(s / 60) % 60, s % 60].map((x) => String(x).padStart(2, '0')).join(':'); } }, 500);

// ------------------------------------------------------------------ outils
let turned = 0;
function fit() {
  const st = $('stage'), f = $('frame'), full = document.fullscreenElement === st, m = full ? 0 : 52;
  let W = st.clientWidth - m, H = st.clientHeight - m; if (turned % 2) [W, H] = [H, W];
  const k = Math.min(W / dims[0], H / dims[1]); if (!(k > 0)) return;
  const b = full ? 0 : 20;
  f.style.width = dims[0] * k + b + 'px'; f.style.height = dims[1] * k + b + 'px'; f.style.flex = 'none'; f.style.transform = 'rotate(' + turned * 90 + 'deg)';
  if (ink.width !== dims[0] || ink.height !== dims[1]) { ink.width = dims[0]; ink.height = dims[1]; }
}
new ResizeObserver(fit).observe($('stage')); document.addEventListener('fullscreenchange', fit);
$('full').onclick = () => { const s = $('stage'), f = s.requestFullscreen || s.webkitRequestFullscreen; if (f) f.call(s); };
$('turn').onclick = () => { turned = (turned + 1) % 4; fit(); };
$('shot').onclick = () => {
  if (!video.videoWidth || !$('cover').hidden) return;
  const c = document.createElement('canvas'); c.width = video.videoWidth; c.height = video.videoHeight;
  const x = c.getContext('2d'); x.drawImage(video, 0, 0); x.drawImage(ink, 0, 0, c.width, c.height);
  c.toBlob((b) => { const a = document.createElement('a'), n = new Date(); a.href = URL.createObjectURL(b); a.download = 'Reflet ' + [n.getHours(), n.getMinutes(), n.getSeconds()].map((q) => String(q).padStart(2, '0')).join('-') + '.png'; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000); });
};
function clearInk() { ink.getContext('2d').clearRect(0, 0, ink.width, ink.height); }
$('wipe').onclick = clearInk;
$('pen').onclick = () => { const on = !ink.classList.contains('on'); ink.classList.toggle('on', on); $('pen').setAttribute('aria-pressed', on); $('wipe').hidden = !on; };
let pt = null;
const at = (e) => [e.offsetX / ink.clientWidth * ink.width, e.offsetY / ink.clientHeight * ink.height];
ink.onpointerdown = (e) => { ink.setPointerCapture(e.pointerId); pt = at(e); };
ink.onpointermove = (e) => { if (!pt) return; const p = at(e), x = ink.getContext('2d'); x.strokeStyle = '#FF3D14'; x.lineWidth = Math.max(...dims) / 160; x.lineCap = 'round'; x.beginPath(); x.moveTo(...pt); x.lineTo(...p); x.stroke(); pt = p; };
ink.onpointerup = ink.onpointercancel = () => { pt = null; };
say('', '', T('connecting'), T('moment'));
connect();
