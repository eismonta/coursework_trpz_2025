const stack = document.getElementById('layer-stack');
const bgImg = document.getElementById('bg-layer');
const canvas = document.getElementById('draw-layer');
const ctx = canvas.getContext('2d');
const msg = document.getElementById('status-msg');

let rotateDeg = 0;
let scaleX_Pct = 100;
let scaleY_Pct = 100;
let cropper = null; 
let tool = 'brush', isDrawing = false;

// --- МАЛЮВАННЯ ---
canvas.addEventListener('mousedown', e => { isDrawing=true; draw(e); });
canvas.addEventListener('mousemove', draw);

// ВАЖЛИВО: Повернули sync() сюди. 
// Тепер кожен штрих зберігається в історію окремо.
canvas.addEventListener('mouseup', () => { 
    isDrawing = false; 
    ctx.beginPath(); 
    sync(); 
});

function draw(e) {
    if (!isDrawing) return;
    const r = canvas.getBoundingClientRect();
    const scaleX = canvas.width / r.width;
    const scaleY = canvas.height / r.height;

    const x = (e.clientX - r.left) * scaleX;
    const y = (e.clientY - r.top) * scaleY;

    ctx.lineWidth = 10; ctx.lineCap = 'round';
    ctx.globalCompositeOperation = tool === 'brush' ? 'source-over' : 'destination-out';
    ctx.strokeStyle = 'rgba(255,0,0,0.8)';
    ctx.lineTo(x, y); ctx.stroke(); ctx.beginPath(); ctx.moveTo(x, y);
}

function setTool(t) { 
    tool=t; 
    document.querySelectorAll('.tool').forEach(b=>b.classList.remove('active')); 
    document.getElementById('btn-'+t).classList.add('active'); 
}

// --- ТРАНСФОРМАЦІЯ ---
function previewTransform() {
    rotateDeg = parseInt(document.getElementById('rotateRange').value);
    scaleX_Pct = parseInt(document.getElementById('scaleXRange').value);
    scaleY_Pct = parseInt(document.getElementById('scaleYRange').value);
    document.getElementById('rotateVal').innerText = rotateDeg + "°";
    document.getElementById('scaleXVal').innerText = scaleX_Pct + "%";
    document.getElementById('scaleYVal').innerText = scaleY_Pct + "%";
    stack.style.transform = `rotate(${rotateDeg}deg) scale(${scaleX_Pct/100}, ${scaleY_Pct/100})`;
}

async function applyVisualTransform() {
    if (rotateDeg === 0 && scaleX_Pct === 100 && scaleY_Pct === 100) return;
    msg.innerText = "Застосування...";
    
    // Використовуємо req(), бо він робить додатковий сейв перед зміною
    if (rotateDeg !== 0) await req(`/api/transform/rotate/${rotateDeg}`, {});
    
    if (scaleX_Pct !== 100 || scaleY_Pct !== 100) {
        const newW = Math.floor(bgImg.naturalWidth * (scaleX_Pct / 100));
        const newH = Math.floor(bgImg.naturalHeight * (scaleY_Pct / 100));
        await req('/api/transform/resize', { width: newW, height: newH });
    }
    
    resetControls();
    msg.innerText = "Готово";
}

async function quickRotate(angle) {
    msg.innerText = "Поворот...";
    resetControls();
    await req(`/api/transform/rotate/${angle}`, {});
    msg.innerText = "Готово";
}

function resetControls() {
    rotateDeg = 0; scaleX_Pct = 100; scaleY_Pct = 100;
    document.getElementById('rotateRange').value = 0;
    document.getElementById('scaleXRange').value = 100;
    document.getElementById('scaleYRange').value = 100;
    document.getElementById('rotateVal').innerText = "0°";
    document.getElementById('scaleXVal').innerText = "100%";
    document.getElementById('scaleYVal').innerText = "100%";
    stack.style.transform = "none";
}

// --- КРОП ---
function startCropMode() {
    if (!bgImg.src) return alert("Немає фото!");
    resetControls();
    canvas.style.display = 'none';
    cropper = new Cropper(bgImg, { viewMode: 1, autoCropArea: 0.8 });
    document.getElementById('btn-start-crop').style.display = 'none';
    document.getElementById('crop-actions').style.display = 'flex';
    msg.innerText = "Виділіть область...";
}

async function confirmCrop() {
    if (!cropper) return;
    const d = cropper.getData(true);
    stopCropMode();
    await req('/api/transform/crop', { x: d.x, y: d.y, width: d.width, height: d.height });
}

function stopCropMode() {
    if (cropper) { cropper.destroy(); cropper = null; }
    canvas.style.display = 'block';
    document.getElementById('btn-start-crop').style.display = 'block';
    document.getElementById('crop-actions').style.display = 'none';
    msg.innerText = "";
}

// --- API ---
// Ця функція для кнопок (трансформації, кроп)
// Вона робить Force Sync перед дією
async function req(url, data) {
    await fetch('/api/update', { 
        method: 'POST', 
        headers: {'Content-Type': 'application/json'}, 
        body: JSON.stringify({ image: canvas.toDataURL() }) 
    });
    
    const res = await fetch(url, { method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(data) });
    if(res.ok) await updateView(await res.json(), true);
    return res;
}

async function upload() {
    const fd = new FormData(); fd.append("file", document.getElementById('fileInput').files[0]);
    const res = await fetch('/api/upload', { method: 'POST', body: fd });
    if(res.ok) await updateView(await res.json(), true);
}

// Ця функція викликається при mouseup (малюванні)
// Вона просто зберігає стан, не оновлюючи екран (щоб не миготіло)
async function sync() {
    await fetch('/api/update', { 
        method: 'POST', 
        headers: {'Content-Type': 'application/json'}, 
        body: JSON.stringify({ image: canvas.toDataURL() }) 
    });
}

async function apply(type) {
    msg.innerText = "Обробка..."; 
    await sync(); // Зберігаємо малюнок перед фільтром
    const res = await fetch('/api/process/'+type, { method: 'POST' });
    if(res.ok) {
        const data = await res.json();
        bgImg.src = "data:image/png;base64," + data.image;
        msg.innerText = "Готово";
    }
}

async function undoAction() { 
    const res = await fetch('/api/undo', { method: 'POST' }); 
    if(res.ok) await updateView(await res.json(), true);
    else msg.innerText = "Неможливо (Undo)";
}

async function redoAction() { 
    const res = await fetch('/api/redo', { method: 'POST' }); 
    if(res.ok) await updateView(await res.json(), true);
    else msg.innerText = "Неможливо (Redo)";
}

function updateView(data, clearCanvas = false) {
    return new Promise((resolve) => {
        document.getElementById('p').style.display = 'none';
        document.getElementById('layer-stack').style.display = 'block';
        
        bgImg.onload = () => {
            canvas.width = bgImg.naturalWidth;
            canvas.height = bgImg.naturalHeight;
            
            if(clearCanvas) ctx.clearRect(0,0,canvas.width,canvas.height);

            if (data.drawingImage) {
                const drawImg = new Image();
                drawImg.onload = () => {
                    ctx.drawImage(drawImg, 0, 0);
                    resolve();
                };
                drawImg.src = "data:image/png;base64," + data.drawingImage;
            } else {
                resolve();
            }
            bgImg.onload = null;
        };
        bgImg.src = "data:image/png;base64," + data.image;
    });
}

// ЕКСПОРТ
function toggleQuality() {
    document.getElementById('qualityRow').style.display = (document.getElementById('saveFormat').value === 'jpg') ? 'flex' : 'none';
}

async function downloadImage() {
    await sync();
    const fmt = document.getElementById('saveFormat').value;
    const q = document.getElementById('qualityRange').value / 10;
    msg.innerText = "Завантаження...";
    
    const res = await fetch(`/api/download?format=${fmt}&quality=${q}`, { method: 'GET' });
    if(res.ok) {
        const url = window.URL.createObjectURL(await res.blob());
        const a = document.createElement('a');
        a.href = url; a.download = "image." + fmt;
        document.body.appendChild(a); a.click(); a.remove();
        msg.innerText = "ОК";
    } else alert("Помилка");
}

async function archive() { 
    if(confirm("Архівувати?")) { 
        await fetch('/api/archive', { method: 'POST' }); 
        canvas.style.pointerEvents = 'none'; 
        msg.innerText = "Locked"; 
    } 
}