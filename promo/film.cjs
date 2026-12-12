const { createCanvas, loadImage, GlobalFonts } = require("@napi-rs/canvas");
const fs = require("node:fs"),
  { once } = require("node:events");
const wide = process.argv.includes("wide"),
  proof = process.argv.includes("proof");
const W = wide ? 1920 : 1080,
  H = wide ? 1080 : 1920,
  scale = proof ? 0.35 : 1;
const surface = createCanvas(W * scale, H * scale),
  c = surface.getContext("2d");
c.scale(scale, scale);
for (let weight of [550, 790])
  GlobalFonts.registerFromPath("build/" + weight + ".ttf", "Face" + weight);
const clamp = (v) => Math.min(1, Math.max(0, v)),
  lerp = (a, b, u) => a + (b - a) * u;
const ease = (u) => clamp(u) ** 3 * (10 + clamp(u) * (-15 + 6 * clamp(u)));
let t, rooms, map, channels, advice, icon;
const move = (start, d = 0.6) => ease((t - start) / d),
  out = (start, d = 0.6) => 1 - (1 - clamp((t - start) / d)) ** 4;
const white = "#fbfaff",
  cyan = "#67ecff",
  pink = "#ff88c9",
  lime = "#e9ff75";
function group(x, y, s, angle, opacity, draw) {
  if (opacity <= 0) return;
  c.save();
  c.translate(x, y);
  c.rotate(angle);
  c.scale(s, s);
  c.globalAlpha *= opacity;
  draw();
  c.restore();
}
function box(x, y, w, h, r, color) {
  c.beginPath();
  c.roundRect(x, y, w, h, r);
  if (color) {
    c.fillStyle = color;
    c.fill();
  }
}
function label(str, x, y, size, color = white, weight = 790, align = "center") {
  c.font = size + "px Face" + weight;
  c.textAlign = align;
  c.fillStyle = color;
  c.letterSpacing = -size * (weight === 790 ? 0.027 : 0.008) + "px";
  c.fillText(str, x, y);
}
function grad(x, y, X, Y, colors) {
  const g = c.createLinearGradient(x, y, X, Y);
  colors.forEach((col, i) => g.addColorStop(i / (colors.length - 1), col));
  return g;
}
function halo(x, y, r, col) {
  const g = c.createRadialGradient(x, y, 0, x, y, r);
  g.addColorStop(0, col);
  g.addColorStop(1, col.slice(0, 7) + "00");
  c.fillStyle = g;
  c.fillRect(x - r, y - r, 2 * r, 2 * r);
}
function background() {
  c.fillStyle = "#050822";
  c.fillRect(0, 0, W, H);
  halo(W * (0.32 + 0.2 * Math.sin(0.73 * t)), H * 0.43, 1060, "#163afe88");
  halo(W * 0.88, H * 0.76, 860, "#aa15ee54");
  const front = move(3.5) - move(16.6);
  for (let k = 0; k < 2; k++) {
    const base =
      H * (wide ? 0.85 : 0.76) + 120 * front + move(16.75) * (wide ? 140 : 260);
    const mid =
      W * (0.5 + (k ? 1 : -1) * (0.24 + 0.135 * Math.sin(t * 1.6 + k)));
    const height =
      (wide ? 395 : 550) *
      (1 - 0.52 * front) *
      (1 + 0.16 * Math.sin(t * 3 + k));
    const col = k ? "#ff37b8" : "#16ddff";
    halo(mid, base - height * 0.48, 540, col + "33");
    for (let j = 0; j < 39; j++) {
      const f = j / 38,
        x = mid + (k ? -1 : 1) * f * W * 0.29,
        y = base + f * 232,
        h = height * (1 - 0.48 * f);
      const w = W * (0.19 + 0.08 * f);
      c.beginPath();
      c.moveTo(-50, y);
      c.lineTo(x - w * 2, y);
      c.bezierCurveTo(x - w * 0.62, y, x - w * 0.84, y - h, x, y - h);
      c.bezierCurveTo(x + w * 0.84, y - h, x + w * 0.62, y, x + w * 2, y);
      c.lineTo(W + 50, y);
      c.globalAlpha = (0.62 - 0.49 * f) * (0.95 - 0.49 * front);
      c.strokeStyle = col;
      c.lineWidth = j === 0 ? 4 : 1.55;
      c.stroke();
      if (!j) {
        c.fillStyle = grad(0, y - h, 0, y, [col + "ba", col + "00"]);
        c.fill();
      }
    }
    c.globalAlpha = 1;
  }
}
function intro() {
  const a = move(1.55, 0.7),
    exit = move(3.55, 0.64);
  const x = W / 2,
    y = H * (wide ? 0.51 : 0.5);
  group(x, y - 180 * exit, 1 + 0.1 * exit, 0, 1 - exit, () => {
    for (let i = 0; i < 2; i++) {
      const u = i ? a : 1 - a;
      group(
        0,
        (wide ? -303 : -484) + (i ? 1 : -1) * 100 * (1 - u),
        1,
        0,
        u,
        () =>
          label(i ? "Different room." : "Same Wi-Fi.", 0, 0, wide ? 126 : 124),
      );
    }
    group(
      0,
      0,
      (wide ? 0.88 : 1.22) *
        (0.86 + 0.14 * out(0, 0.68) + 0.04 * Math.sin(t * 3.14)),
      0,
      1,
      () => {
        const color =
          "rgb(" +
          [147 + 108 * a, 237 - 83 * a, 131 - 8 * a].map(Math.round).join(",") +
          ")";
        for (let j = 0; j < 4; j++) {
          const f = (t * 0.58 + j / 4) % 1;
          c.beginPath();
          c.arc(0, 0, 202 + f * 217, 0, Math.PI * 2);
          c.strokeStyle = color;
          c.globalAlpha = (1 - f) ** 2 * 0.7 * (1 - exit);
          c.lineWidth = 3;
          c.stroke();
        }
        c.globalAlpha = 1 - exit;
        c.beginPath();
        for (let i = 0; i <= 480; i++) {
          const p = (i * Math.PI) / 240,
            r = 193 + 8 * Math.sin(11 * p - 2.4 * t);
          c.lineTo(r * Math.cos(p), r * Math.sin(p));
        }
        c.closePath();
        c.fillStyle = color;
        c.fill();
        c.save();
        c.clip();
        c.fillStyle = "#ffffff73";
        c.fillRect(-205, -205, 410, 410 * (0.15 + 0.55 * a));
        c.restore();
        label(Math.round(85 - 55 * a) + "%", 0, 42, 124, "#11162a");
      },
    );
    for (let i = 0; i < 2; i++) {
      const u = i ? a : 1 - a;
      group(0, (wide ? 319 : 463) + 48 * (1 - u), 1, 0, u, () =>
        label(i ? "Bedroom" : "Living room", 0, 0, wide ? 66 : 78, white, 550),
      );
    }
  });
}
function headline(start, line1, line2, col) {
  const leave = move({ 4: 8, 8: 12, 12: 17 }[start] - 0.66, 0.34);
  if (!wide && start === 4 && t > 5.65) return;
  const x = wide ? 132 : W / 2;
  for (let i = 0; i < 2; i++) {
    const f = out(start - 0.16 + i * 0.095, 0.68);
    group(
      x,
      (wide ? 485 : 268) + i * (wide ? 131 : 123) + 95 * (1 - f) - 65 * leave,
      1,
      0,
      f * (1 - leave) * (!wide && start === 4 ? 1 - move(5.21, 0.42) : 1),
      () => {
        label(
          i ? line2 : line1,
          0,
          0,
          wide ? 126 : 123,
          i ? col : white,
          790,
          wide ? "left" : "center",
        );
      },
    );
  }
}
function ping(x, y, start, r = 100, col = "#303cc3") {
  const f = clamp((t - start) / 0.68);
  if (f === 0 || f === 1) return;
  group(x, y, 1, 0, 1 - f, () => {
    c.strokeStyle = col;
    c.lineWidth = 10;
    c.beginPath();
    c.arc(0, 0, r * (0.32 + 0.9 * out(start, 0.68)), 0, Math.PI * 2);
    c.stroke();
    c.fillStyle = col + "63";
    c.fill();
  });
}
function phone(pic, x, y, w, angle, draw) {
  group(x, y, w / 1080, angle, 1, () => {
    c.shadowColor = "#01021ea0";
    c.shadowBlur = 55 * scale;
    c.shadowOffsetY = 28 * scale;
    box(
      -576,
      -36,
      1152,
      2412,
      151,
      grad(-576, 0, 576, 520, [
        "#e9ecff",
        "#697595",
        "#25283e",
        "#c0c5e7",
        "#666d91",
      ]),
    );
    c.shadowColor = "transparent";
    box(-570, -30, 1140, 2400, 145, "#090b17");
    c.translate(-540, 0);
    box(0, 0, 1080, 2340, 116);
    c.clip();
    c.drawImage(pic, 0, 0, 1080, 2340);
    draw();
    c.fillStyle = "#0b0c17";
    c.beginPath();
    c.arc(540, 40, 21, 0, Math.PI * 2);
    c.fill();
  });
}
function product() {
  const entry = out(3.64, 0.88),
    zoom = move(5.3, 0.84),
    swap = move(7.4, 0.84),
    next = move(11.55, 0.86),
    end = move(16.47, 0.67);
  const x = (wide ? 1410 : 540) + 280 * (1 - entry);
  const top = wide ? 86 : 565;
  let w =
    (wide ? 524 : 720) + zoom * (wide ? 201 : 210) + 15 * Math.sin(t * 1.3);
  let y = top + (1 - entry) * H - zoom * (wide ? 572 : 690);
  if (t < 8.26) {
    group(x - W * swap, 0, 1, 0, 1 - swap, () =>
      phone(
        rooms,
        0,
        y,
        w,
        -0.03 + 0.036 * zoom + 0.14 * (1 - entry) - 0.12 * swap,
        () => {
          if (zoom > 0) {
            c.fillStyle = "rgba(18,12,58," + 0.43 * zoom + ")";
            c.fillRect(0, 0, 1080, 1305);
            c.fillRect(0, 1861, 1080, 479);
          }
          ping(277, 2044, 6.96);
        },
      ),
    );
  }
  if (t >= 7.4 && t < 12.42) {
    const pan = move(9.25, 1.5);
    phone(
      map,
      x + W * (1 - swap) - W * next,
      top - (wide ? 115 : 5) - pan * (wide ? 185 : 44),
      (wide ? 611 : 775) + pan * 65,
      0.1 * (1 - swap) - 0.12 * next + 0.022 * Math.cos(t),
      () => {
        for (const [i, X, Y] of [
          [0, 386, 1734],
          [1, 887, 1011],
          [2, 705, 620],
        ])
          ping(X, Y, 8.75 + i * 0.75, 123, "#ffffff");
      },
    );
  }
  if (t >= 11.55) {
    const up = move(14.77, 0.58);
    phone(
      channels,
      x + W * (1 - next),
      top + (wide ? -154 : -102) - (wide ? 300 : 26) * up + H * end,
      (wide ? 700 : 850) - up * 40,
      0.11 * (1 - next) + 0.018 * Math.sin(t) + 0.12 * end,
      () => {
        ping(288, 1470, 14.56);
        if (up) {
          c.fillStyle = "rgba(0,0,0," + 0.32 * up + ")";
          c.fillRect(0, 0, 1080, 2340);
          c.drawImage(
            advice,
            0,
            735,
            1080,
            1605,
            0,
            735 + 1605 * (1 - up),
            1080,
            1605,
          );
        }
      },
    );
  }
  if (t < 8) headline(4, "Compare", "each room.", cyan);
  else if (t < 12) headline(8, "Map your", "weak spots.", pink);
  else headline(12, "Find a quieter", "channel.", lime);
}
function outro() {
  const y = H / 2 - (wide ? 80 : 104),
    f = out(16.81, 0.74);
  group(W / 2, y - 150 + 110 * (1 - f), 0.78 + 0.22 * f, 0, f, () => {
    halo(0, 0, 415, "#2474ff98");
    box(-139, -139, 278, 278, 68);
    c.clip();
    c.drawImage(icon, -139, -139, 278, 278);
  });
  const g = out(17.1, 0.65),
    h = out(17.46, 0.55);
  group(W / 2, y + 166 + 70 * (1 - g), 1, 0, g, () =>
    label("WiFi Weakspot", 0, 0, wide ? 148 : 126),
  );
  group(W / 2, y + 280 + 54 * (1 - h), 1, 0, h, () =>
    label("Get it on Google Play", 0, 0, wide ? 58 : 62, white, 550),
  );
}
async function run() {
  [rooms, map, channels, advice, icon] = await Promise.all(
    ["rooms", "coverage", "channels", "channel-advice", "icon"].map((a) =>
      loadImage(
        a === "icon"
          ? "../store-listing/en-US/graphics/app-icon.png"
          : "screens/" + a + ".png",
      ),
    ),
  );
  function frame(sec) {
    t = sec;
    background();
    if (t < 4.2) intro();
    if (t > 3.64 && t < 17.14) product();
    if (t > 16.81) outro();
  }
  if (process.argv.includes("cover")) {
    t = 9;
    background();
    const left = wide ? 138 : 108;
    group(left + 56, wide ? 275 : 205, 1, 0, 1, () => {
      label("WiFi Weakspot", 87, 21, 62, white, 550, "left");
      box(-56, -56, 112, 112, 30);
      c.clip();
      c.drawImage(icon, -56, -56, 112, 112);
    });
    label(
      "Find your Wi-Fi",
      left,
      wide ? 516 : 459,
      wide ? 125 : 121,
      white,
      790,
      "left",
    );
    label(
      "weak spots.",
      left,
      wide ? 657 : 593,
      wide ? 139 : 134,
      pink,
      790,
      "left",
    );
    phone(
      map,
      wide ? 1435 : 513,
      wide ? 98 : 736,
      wide ? 645 : 805,
      0.075,
      () => {},
    );
    fs.writeFileSync(
      "Cover-" + (wide ? "wide" : "vertical") + ".jpg",
      surface.toBuffer("image/jpeg", 97),
    );
    return;
  }
  if (proof) {
    const sheet = createCanvas(surface.width * 4, surface.height * 2),
      ctx = sheet.getContext("2d");
    [0.9, 2.8, 5, 6.7, 10.7, 13.5, 16, 19].forEach((at, i) => {
      frame(at);
      ctx.drawImage(
        surface,
        (i % 4) * surface.width,
        (i >> 2) * surface.height,
      );
    });
    fs.writeFileSync(
      "build/" + (wide ? "wide" : "tall") + ".jpg",
      sheet.toBuffer("image/jpeg", 93),
    );
    return;
  }
  for (let i = 0; i < 600; i++) {
    frame(i / 30);
    if (!process.stdout.write(surface.data()))
      await once(process.stdout, "drain");
  }
}
run();
