<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import { RoundedBoxGeometry } from 'three/examples/jsm/geometries/RoundedBoxGeometry.js'
import type { SkyMode, SkyNode } from './skyline'

const props = withDefaults(defineProps<{ nodes: SkyNode[]; height?: string; mode?: SkyMode }>(), {
  height: '380px',
  mode: 'mastery',
})
const emit = defineEmits<{ (e: 'select', node: SkyNode): void }>()

/* ---------------- 视觉常量（对应「清晓·学院蓝」设计系统） ---------------- */
const C_GOOD = 0x159a74 // 掌握良好 ≥80
const C_MID = 0x2f7fbf // 基本掌握 60~79
const C_LOW = 0xd0683c // 薄弱 <60
const C_NONE = 0xc0ccd8 // 未练习
const C_FALLBACK = 0x2f7fbf
const FOG_COLOR = 0xe9f1f9
const BLOCK_PALETTE = [0x2777b5, 0xd9820f, 0x149a72, 0x6d5bd0, 0xc2557a, 0x2a9d8f, 0x4f7fd6, 0xb7791f]

/* ---------------- 布局常量 ---------------- */
const CELL = 1.06 // 知识点柱体在块内的间距
const BAR_SIZE = 0.62
const BLOCK_PAD = 0.54
const BLOCK_GAP = 0.95
const KPS_PER_ROW = 4
const TOWER_SIZE = 1.25
const TOWER_BLOCK = 3.3
const TOWER_GAP = 0.9
const MAX_BAR_H = 3.85
const GROW_MS = 720
const GROW_STAGGER_MAX = 380

/* ---------------- 相机常量 ---------------- */
const FOV = 40
const ELEV_DEG = 36
const TAN_HALF_FOV = Math.tan(THREE.MathUtils.degToRad(FOV / 2))

/* ---------------- 组件状态 ---------------- */
const stage = ref<HTMLDivElement | null>(null)
const host = ref<HTMLDivElement | null>(null)
const failed = ref(false)
const viewMode = ref<'persp' | 'top'>('persp')
const tip = ref<{ x: number; y: number; node: SkyNode } | null>(null)

let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let controls: OrbitControls | null = null
let keyLight: THREE.DirectionalLight | null = null
let world: THREE.Group | null = null
let frame = 0
let needsRender = true
let dragging = false
let fitted = false
let animStart = 0
let hoverMesh: THREE.Mesh | null = null
let groundSpan = 30

let boundsW = 0
let boundsD = 0
let boundsH = 0

const defaultTarget = new THREE.Vector3(0, 1, 0)
let defaultPos = new THREE.Vector3(0, 14, 22)
let topPos = new THREE.Vector3(0, 26, 3)

let tween: { from: THREE.Vector3; to: THREE.Vector3; start: number; dur: number } | null = null

interface BarItem {
  mesh: THREE.Mesh
  target: number
  delay: number
}
let bars: BarItem[] = []
let pickables: THREE.Mesh[] = []

const raycaster = new THREE.Raycaster()
const pointer = new THREE.Vector2()
let ro: ResizeObserver | null = null
let downX = 0
let downY = 0
let downT = 0

const summary = computed(() => {
  const list = props.nodes
  if (!list.length) return ''
  if (props.mode === 'catalog') {
    const total = list.reduce((s, n) => s + Number(n.totalCount ?? 0), 0)
    return `${list.length} 个科目 · 共 ${total} 题`
  }
  const subjects = new Set(list.map((n) => n.subjectName || '未分类')).size
  const practiced = list.filter((n) => Number(n.totalCount ?? 0) > 0).length
  return `${subjects} 个科目 · ${list.length} 个知识点 · 已练 ${practiced}`
})

/* ---------------- 小工具 ---------------- */
function clamp(v: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, v))
}

function resolveTint(color: string | undefined, idx: number): number {
  if (color && /^#[0-9a-fA-F]{6}$/.test(color)) return parseInt(color.slice(1), 16)
  return BLOCK_PALETTE[idx % BLOCK_PALETTE.length] ?? C_FALLBACK
}

function mixColor(a: number, b: number, t: number): number {
  return new THREE.Color(a).lerp(new THREE.Color(b), t).getHex()
}

function roundedRectShape(w: number, d: number, r: number): THREE.Shape {
  const s = new THREE.Shape()
  const x = -w / 2
  const y = -d / 2
  const rr = Math.min(r, w / 2, d / 2)
  s.moveTo(x + rr, y)
  s.lineTo(x + w - rr, y)
  s.quadraticCurveTo(x + w, y, x + w, y + rr)
  s.lineTo(x + w, y + d - rr)
  s.quadraticCurveTo(x + w, y + d, x + w - rr, y + d)
  s.lineTo(x + rr, y + d)
  s.quadraticCurveTo(x, y + d, x, y + d - rr)
  s.lineTo(x, y + rr)
  s.quadraticCurveTo(x, y, x + rr, y)
  return s
}

/** 用 Canvas 生成科目名称的胶囊标签贴图（Sprite，始终朝向镜头） */
function createLabelSprite(text: string, tint: number, maxWidth: number): THREE.Sprite {
  const fontSize = 46
  const padX = 26
  const font = `600 ${fontSize}px "PingFang SC", "Microsoft YaHei", "Noto Sans SC", sans-serif`
  const measure = document.createElement('canvas').getContext('2d')
  let textW = text.length * fontSize
  if (measure) {
    measure.font = font
    textW = measure.measureText(text).width
  }
  const w = Math.ceil(textW + padX + 26 + 18)
  const h = Math.ceil(fontSize * 1.8)
  const canvas = document.createElement('canvas')
  canvas.width = w
  canvas.height = h
  const ctx = canvas.getContext('2d')
  if (ctx) {
    const tintCss = `#${tint.toString(16).padStart(6, '0')}`
    // 胶囊底
    const r = (h - 6) / 2
    ctx.beginPath()
    ctx.moveTo(3 + r, 3)
    ctx.lineTo(w - 3 - r, 3)
    ctx.arcTo(w - 3, 3, w - 3, 3 + r, r)
    ctx.arcTo(w - 3, h - 3, w - 3 - r, h - 3, r)
    ctx.lineTo(3 + r, h - 3)
    ctx.arcTo(3, h - 3, 3, h - 3 - r, r)
    ctx.arcTo(3, 3, 3 + r, 3, r)
    ctx.closePath()
    ctx.fillStyle = 'rgba(255,255,255,0.9)'
    ctx.fill()
    ctx.lineWidth = 3
    ctx.strokeStyle = 'rgba(27,94,158,0.18)'
    ctx.stroke()
    // 科目色圆点
    ctx.beginPath()
    ctx.arc(padX * 0.62, h / 2, 8, 0, Math.PI * 2)
    ctx.fillStyle = tintCss
    ctx.fill()
    // 文本
    ctx.font = font
    ctx.textBaseline = 'middle'
    ctx.fillStyle = '#1b3350'
    ctx.fillText(text, padX * 0.62 + 18, h / 2 + 2)
  }
  const tex = new THREE.CanvasTexture(canvas)
  tex.colorSpace = THREE.SRGBColorSpace
  tex.anisotropy = 4
  // depthTest: false 让科目标签始终浮在最上层，不会被前排柱体遮住
  const mat = new THREE.SpriteMaterial({ map: tex, transparent: true, depthWrite: false, depthTest: false })
  const sprite = new THREE.Sprite(mat)
  sprite.renderOrder = 20
  let worldH = 0.9
  let worldW = (w / h) * worldH
  if (worldW > maxWidth) {
    worldH *= maxWidth / worldW
    worldW = maxWidth
  }
  sprite.scale.set(worldW, worldH, 1)
  return sprite
}

function barSpec(n: SkyNode, catalog: boolean, maxTotal: number): { h: number; color: number; emissive: number } {
  if (catalog) {
    const total = Math.max(0, Number(n.totalCount ?? 0))
    const h = 0.42 + (total / Math.max(1, maxTotal)) * (MAX_BAR_H - 0.42)
    return { h, color: resolveTint(n.color, 0), emissive: 0.16 }
  }
  const practiced = Number(n.totalCount ?? 0) > 0
  if (!practiced) return { h: 0.15, color: C_NONE, emissive: 0 }
  const score = clamp(Number(n.masteryScore ?? 0), 0, 100)
  const color = score >= 80 ? C_GOOD : score >= 60 ? C_MID : C_LOW
  return { h: 0.5 + (score / 100) * (MAX_BAR_H - 0.5), color, emissive: 0.14 }
}

/* ---------------- 场景构建 ---------------- */
function disposeGroup() {
  if (!world) return
  world.traverse((obj) => {
    const anyObj = obj as unknown as { geometry?: THREE.BufferGeometry; material?: THREE.Material | THREE.Material[] }
    if (anyObj.geometry) anyObj.geometry.dispose()
    const mat = anyObj.material
    if (mat) {
      const list = Array.isArray(mat) ? mat : [mat]
      for (const m of list) {
        const withMap = m as THREE.Material & { map?: THREE.Texture | null }
        if (withMap.map) withMap.map.dispose()
        m.dispose()
      }
    }
  })
  world.clear()
  scene?.remove(world)
  world = null
  pickables = []
  bars = []
  hoverMesh = null
  tip.value = null
}

function build() {
  if (!host.value || !scene) return
  disposeGroup()

  const catalog = props.mode === 'catalog'
  const list = props.nodes

  if (!list.length) {
    fitted = false
    boundsW = 0
    boundsD = 0
    boundsH = 0
    scene.fog = null
    if (camera) {
      camera.position.set(0, 12, 18)
      camera.lookAt(0, 0, 0)
    }
    needsRender = true
    return
  }

  const groups = new Map<string, SkyNode[]>()
  for (const n of list) {
    const key = n.subjectName || '未分类'
    const arr = groups.get(key)
    if (arr) arr.push(n)
    else groups.set(key, [n])
  }

  interface BlockSpec {
    subject: string
    tint: number
    nodes: SkyNode[]
    cols: number
    rows: number
    w: number
    d: number
  }
  const specs: BlockSpec[] = []
  let paletteIdx = 0
  if (catalog) {
    for (const [subject, members] of groups) {
      const first = members[0] ?? { id: '', name: subject }
      const colored = members.find((m) => m.color)
      specs.push({
        subject,
        tint: resolveTint(colored?.color ?? first.color, paletteIdx++),
        nodes: [first],
        cols: 1,
        rows: 1,
        w: TOWER_BLOCK,
        d: TOWER_BLOCK,
      })
    }
  } else {
    for (const [subject, members] of groups) {
      const cols = Math.min(KPS_PER_ROW, Math.max(1, members.length))
      const rows = Math.ceil(members.length / cols)
      const colored = members.find((m) => m.color)
      specs.push({
        subject,
        tint: resolveTint(colored?.color, paletteIdx++),
        nodes: members,
        cols,
        rows,
        w: cols * CELL + BLOCK_PAD * 2,
        d: rows * CELL + BLOCK_PAD * 2,
      })
    }
    // 知识点多的科目排前面，视觉重心更稳
    specs.sort((a, b) => b.nodes.length - a.nodes.length)
  }

  const nBlocks = specs.length
  const gap = catalog ? TOWER_GAP : BLOCK_GAP

  // 自适应行列：按容器宽高比枚举所有行数方案，选出画面利用率最高、且每行数量尽量均分的一种
  const layoutAspect = host.value.clientWidth / Math.max(1, host.value.clientHeight) || 2
  const avgW = specs.reduce((s, b) => s + b.w, 0) / nBlocks
  const avgD = specs.reduce((s, b) => s + b.d, 0) / nBlocks
  let blockCols = 1
  let bestFill = -1
  for (let r = 1; r <= Math.min(nBlocks, 10); r++) {
    const c = Math.ceil(nBlocks / r)
    const rowsN = Math.ceil(nBlocks / c)
    const wEst = c * (avgW + gap) - gap
    const dEst = rowsN * (avgD + gap) - gap
    const fill = estimateFill(wEst, dEst, MAX_BAR_H, layoutAspect)
    if (fill > bestFill + 0.001) {
      bestFill = fill
      blockCols = c
    }
  }
  const maxTotal = Math.max(1, ...list.map((n) => Number(n.totalCount ?? 0)))

  world = new THREE.Group()
  scene.add(world)

  const boxGeo = catalog
    ? new RoundedBoxGeometry(TOWER_SIZE, 1, TOWER_SIZE, 3, 0.09)
    : new RoundedBoxGeometry(BAR_SIZE, 1, BAR_SIZE, 3, 0.055)

  let cursorZ = 0
  let minX = Infinity
  let maxX = -Infinity
  let minZ = Infinity
  let maxZ = -Infinity
  let maxH = 0
  let barIdx = 0

  for (let start = 0; start < specs.length; start += blockCols) {
    const rowSpecs = specs.slice(start, start + blockCols)
    const rowW = rowSpecs.reduce((s, b) => s + b.w, 0) + gap * Math.max(0, rowSpecs.length - 1)
    const rowD = Math.max(...rowSpecs.map((b) => b.d))
    let cursorX = -rowW / 2
    for (const b of rowSpecs) {
      const cx = cursorX + b.w / 2
      const cz = cursorZ + rowD / 2
      cursorX += b.w + gap

      // 地块底托：外沿深色 + 内面浅色，形成“沙盘分区”的层次
      const outerGeo = new THREE.ShapeGeometry(roundedRectShape(b.w + 0.14, b.d + 0.14, 0.36))
      const outer = new THREE.Mesh(
        outerGeo,
        new THREE.MeshStandardMaterial({ color: mixColor(b.tint, 0xffffff, 0.58), roughness: 0.96 }),
      )
      outer.rotation.x = -Math.PI / 2
      outer.position.set(cx, 0.006, cz)
      outer.receiveShadow = true
      world.add(outer)

      const tile = new THREE.Mesh(
        new THREE.ShapeGeometry(roundedRectShape(b.w, b.d, 0.3)),
        new THREE.MeshStandardMaterial({ color: mixColor(b.tint, 0xffffff, 0.85), roughness: 0.96 }),
      )
      tile.rotation.x = -Math.PI / 2
      tile.position.set(cx, 0.012, cz)
      tile.receiveShadow = true
      world.add(tile)

      // 科目名标签，放在地块朝向镜头的一侧
      const label = createLabelSprite(b.subject, b.tint, catalog ? TOWER_BLOCK + 0.5 : CELL * KPS_PER_ROW + BLOCK_PAD)
      label.position.set(cx, 0.55, cz + b.d / 2 + 0.58)
      world.add(label)

      for (let i = 0; i < b.nodes.length; i++) {
        const n = b.nodes[i]
        if (!n) continue
        const col = i % b.cols
        const rowI = Math.floor(i / b.cols)
        let inRow = b.cols
        if (!catalog && rowI === b.rows - 1) inRow = b.nodes.length - rowI * b.cols
        const px = catalog ? cx : cx + (col - (inRow - 1) / 2) * CELL
        const pz = catalog ? cz : cz + (rowI - (b.rows - 1) / 2) * CELL

        const spec = barSpec(n, catalog, maxTotal)
        const mat = new THREE.MeshStandardMaterial({
          color: spec.color,
          roughness: spec.color === C_NONE ? 0.88 : 0.42,
          metalness: spec.color === C_NONE ? 0 : 0.14,
          emissive: spec.color,
          emissiveIntensity: spec.emissive,
        })
        const mesh = new THREE.Mesh(boxGeo, mat)
        mesh.position.set(px, 0.018, pz)
        mesh.scale.y = 0.001
        mesh.castShadow = true
        mesh.receiveShadow = true
        mesh.userData = { node: n, emissive: spec.emissive }
        world.add(mesh)
        pickables.push(mesh)
        bars.push({ mesh, target: spec.h, delay: Math.min(GROW_STAGGER_MAX, barIdx * 3) })
        barIdx++
        if (spec.h > maxH) maxH = spec.h
      }

      minX = Math.min(minX, cx - b.w / 2 - 0.07)
      maxX = Math.max(maxX, cx + b.w / 2 + 0.07)
      minZ = Math.min(minZ, cz - b.d / 2 - 0.07)
      maxZ = Math.max(maxZ, cz + b.d / 2 + 0.58 + 0.5)
    }
    cursorZ += rowD + gap
  }

  // 将整体居中到世界原点
  const centerX = (minX + maxX) / 2
  const centerZ = (minZ + maxZ) / 2
  world.position.set(-centerX, 0, -centerZ)
  boundsW = maxX - minX
  boundsD = maxZ - minZ
  boundsH = maxH
  groundSpan = Math.max(boundsW, boundsD, 18)

  // 接影地面（只渲染阴影，背景渐变透出）
  const ground = new THREE.Mesh(
    new THREE.PlaneGeometry(groundSpan + 80, groundSpan + 80),
    new THREE.ShadowMaterial({ color: 0x1b3a57, opacity: 0.13 }),
  )
  ground.rotation.x = -Math.PI / 2
  ground.position.set(centerX, 0.002, centerZ)
  ground.receiveShadow = true
  world.add(ground)

  // 细网格，提供空间参照
  const divisions = Math.max(8, Math.round(groundSpan / 1.25))
  const grid = new THREE.GridHelper(groundSpan + 8, divisions, 0xc4d4e4, 0xd9e5ef)
  const gridMat = grid.material
  if (!Array.isArray(gridMat)) {
    gridMat.transparent = true
    gridMat.opacity = 0.55
  }
  grid.position.set(centerX, 0.001, centerZ)
  world.add(grid)

  animStart = performance.now()
  fitCamera()
  needsRender = true
}

/** 估算某组布局尺寸在给定宽高比下的画面填充率（取横纵两个方向的较小值） */
function estimateFill(w: number, d: number, h: number, aspect: number): number {
  const vTan = TAN_HALF_FOV
  const elev = THREE.MathUtils.degToRad(ELEV_DEG)
  const projH = d * Math.sin(elev) + h * Math.cos(elev)
  const halfDepth = (d * Math.cos(elev) + h * Math.sin(elev)) / 2
  const distV = halfDepth + projH / 2 / (vTan * 0.8)
  const distH = halfDepth * 0.5 + w / 2 / (vTan * aspect * 0.9)
  const dist = Math.max(distV, distH, 8)
  const fillW = w / (2 * dist * vTan * aspect)
  const fillH = projH / (2 * dist * vTan)
  return Math.min(fillW, fillH)
}

function fitCamera() {
  if (!camera || !controls || !host.value || boundsW <= 0) return
  const w = host.value.clientWidth
  const h = Math.max(1, host.value.clientHeight)
  if (w < 2) return
  const aspect = w / h
  const vTan = Math.tan(THREE.MathUtils.degToRad(camera.fov / 2))
  const elev = THREE.MathUtils.degToRad(ELEV_DEG)
  const projH = boundsD * Math.sin(elev) + boundsH * Math.cos(elev)
  const projW = boundsW
  // 近大远小：把“前排离镜头更近”造成的透视放大也算进取景距离，避免边缘柱体与标签被裁切
  const halfDepth = (boundsD * Math.cos(elev) + boundsH * Math.sin(elev)) / 2
  const distV = halfDepth + projH / 2 / (vTan * 0.8)
  const distH = halfDepth * 0.5 + projW / 2 / (vTan * aspect * 0.9)
  const dist = Math.max(distV, distH, 8)

  defaultTarget.set(0, Math.min(1.3, boundsH * 0.22), 0)
  const dir = new THREE.Vector3(0, Math.sin(elev), Math.cos(elev))
  defaultPos = defaultTarget.clone().addScaledVector(dir, dist)
  // 俯瞰视角单独取景：上下给角标、标签和图例留出空间，避免俯视时被裁切
  const topDist = Math.max(boundsD / 0.64 / (2 * vTan), boundsW / 0.86 / (2 * vTan * aspect), 8)
  topPos = defaultTarget.clone().add(new THREE.Vector3(0, topDist, topDist * 0.1))

  camera.aspect = aspect
  camera.near = 0.1
  camera.far = dist * 5 + 120
  camera.updateProjectionMatrix()

  controls.minDistance = dist * 0.32
  controls.maxDistance = dist * 1.85
  controls.target.copy(defaultTarget)
  camera.position.copy(defaultPos)
  camera.lookAt(defaultTarget)
  controls.update()

  if (scene) scene.fog = new THREE.Fog(FOG_COLOR, dist * 0.8, dist * 2.2)

  if (keyLight) {
    const span = Math.max(boundsW, boundsD) * 0.62 + 5
    keyLight.position.set(span * 0.55, span * 1.05, span * 0.7)
    keyLight.shadow.camera.left = -span
    keyLight.shadow.camera.right = span
    keyLight.shadow.camera.top = span
    keyLight.shadow.camera.bottom = -span
    keyLight.shadow.camera.near = 1
    keyLight.shadow.camera.far = span * 4
    keyLight.shadow.camera.updateProjectionMatrix()
  }

  fitted = true
  viewMode.value = 'persp'
  tween = null
}

/* ---------------- 交互 ---------------- */
function pickBar(e: PointerEvent): { mesh: THREE.Mesh; node: SkyNode } | null {
  if (!camera || !renderer || !pickables.length) return null
  const rect = renderer.domElement.getBoundingClientRect()
  pointer.x = ((e.clientX - rect.left) / rect.width) * 2 - 1
  pointer.y = -((e.clientY - rect.top) / rect.height) * 2 + 1
  raycaster.setFromCamera(pointer, camera)
  const hits = raycaster.intersectObjects(pickables, false)
  const first = hits[0]
  if (!first) return null
  const mesh = first.object as THREE.Mesh
  const node = (mesh.userData as { node?: SkyNode }).node
  if (!node) return null
  return { mesh, node }
}

function restoreHover() {
  if (!hoverMesh) return
  const mat = hoverMesh.material as THREE.MeshStandardMaterial
  const base = Number((hoverMesh.userData as { emissive?: number }).emissive ?? 0)
  mat.emissiveIntensity = base
  hoverMesh = null
  needsRender = true
}

function clearHover() {
  restoreHover()
  tip.value = null
  if (renderer) renderer.domElement.style.cursor = 'grab'
}

function onPointerDown(e: PointerEvent) {
  downX = e.clientX
  downY = e.clientY
  downT = performance.now()
}

function onPointerMove(e: PointerEvent) {
  if (dragging || !renderer || !stage.value) {
    if (tip.value) clearHover()
    return
  }
  const hit = pickBar(e)
  if (!hit) {
    if (hoverMesh || tip.value) clearHover()
    return
  }
  if (hoverMesh !== hit.mesh) {
    restoreHover()
    hoverMesh = hit.mesh
    const mat = hoverMesh.material as THREE.MeshStandardMaterial
    mat.emissiveIntensity = 0.55
    needsRender = true
  }
  renderer.domElement.style.cursor = 'pointer'
  const srect = stage.value.getBoundingClientRect()
  const x = e.clientX - srect.left
  const y = e.clientY - srect.top
  tip.value = {
    x: Math.min(x + 14, Math.max(8, stage.value.clientWidth - 252)),
    y: Math.min(y + 12, Math.max(8, stage.value.clientHeight - 118)),
    node: hit.node,
  }
}

function onPointerUp(e: PointerEvent) {
  if (performance.now() - downT > 700) return
  if (Math.hypot(e.clientX - downX, e.clientY - downY) > 6) return
  const hit = pickBar(e)
  if (hit) emit('select', hit.node)
}

function onPointerLeave() {
  clearHover()
}

function setView(mode: 'persp' | 'top') {
  if (!camera || !controls || !fitted) return
  viewMode.value = mode
  tween = {
    from: camera.position.clone(),
    to: (mode === 'top' ? topPos : defaultPos).clone(),
    start: performance.now(),
    dur: 620,
  }
  needsRender = true
}

function resetView() {
  setView('persp')
}

defineExpose({
  /** 调试/自检用：读取当前相机位置、目标点与是否处于过渡动画中 */
  debugState: () => ({
    position: camera ? camera.position.toArray() : null,
    target: controls ? controls.target.toArray() : null,
    tweening: tween !== null,
    viewMode: viewMode.value,
  }),
})

/* ---------------- 渲染循环 ---------------- */
function animateBars(now: number): boolean {
  let pending = false
  for (const b of bars) {
    const k = clamp((now - animStart - b.delay) / GROW_MS, 0, 1)
    if (k < 1) pending = true
    const e = 1 - Math.pow(1 - k, 3)
    const h = Math.max(0.001, b.target * e)
    b.mesh.scale.y = h
    b.mesh.position.y = 0.018 + h / 2
  }
  return pending
}

function animate(now: number) {
  frame = window.requestAnimationFrame(animate)
  if (!renderer || !scene || !camera) return
  if (tween) {
    const tw = tween
    const k = clamp((now - tw.start) / tw.dur, 0, 1)
    const e = 1 - Math.pow(1 - k, 3)
    camera.position.lerpVectors(tw.from, tw.to, e)
    camera.lookAt(controls ? controls.target : defaultTarget)
    needsRender = true
    if (k >= 1) {
      tween = null
      controls?.update()
    }
  } else if (controls) {
    controls.update()
  }
  if (bars.length && animateBars(now)) needsRender = true
  if (needsRender) {
    renderer.render(scene, camera)
    needsRender = false
  }
}

function resize() {
  if (!host.value || !renderer || !camera) return
  const w = host.value.clientWidth
  const h = host.value.clientHeight
  if (w < 2 || h < 2) return
  camera.aspect = w / h
  camera.updateProjectionMatrix()
  renderer.setSize(w, h)
  needsRender = true
  if (!fitted && boundsW > 0) fitCamera()
}

/* ---------------- 生命周期 ---------------- */
function init() {
  if (!host.value || renderer) return
  try {
    scene = new THREE.Scene()
    camera = new THREE.PerspectiveCamera(FOV, host.value.clientWidth / Math.max(1, host.value.clientHeight), 0.1, 500)
    camera.position.set(0, 12, 20)
    camera.lookAt(0, 0, 0)

    renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true })
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
    renderer.setSize(host.value.clientWidth || 300, Math.max(1, host.value.clientHeight))
    renderer.setClearColor(0x000000, 0)
    renderer.shadowMap.enabled = true
    renderer.shadowMap.type = THREE.PCFSoftShadowMap
    host.value.appendChild(renderer.domElement)

    const el = renderer.domElement
    el.style.display = 'block'
    el.style.width = '100%'
    el.style.height = '100%'
    el.style.touchAction = 'none'
    el.style.cursor = 'grab'
    el.addEventListener('pointerdown', onPointerDown)
    el.addEventListener('pointermove', onPointerMove)
    el.addEventListener('pointerup', onPointerUp)
    el.addEventListener('pointercancel', onPointerLeave)
    el.addEventListener('pointerleave', onPointerLeave)

    controls = new OrbitControls(camera, el)
    controls.enableDamping = true
    controls.dampingFactor = 0.08
    controls.enablePan = false
    controls.rotateSpeed = 0.72
    controls.zoomSpeed = 0.72
    controls.minPolarAngle = 0.07
    controls.maxPolarAngle = 1.3
    controls.addEventListener('start', () => {
      dragging = true
      clearHover()
    })
    controls.addEventListener('end', () => {
      dragging = false
    })
    controls.addEventListener('change', () => {
      needsRender = true
    })

    scene.add(new THREE.HemisphereLight(0xffffff, 0xd5e2ef, 1.3))
    keyLight = new THREE.DirectionalLight(0xffffff, 2.0)
    keyLight.position.set(14, 22, 14)
    keyLight.castShadow = true
    keyLight.shadow.mapSize.set(1024, 1024)
    keyLight.shadow.bias = -0.0006
    keyLight.shadow.normalBias = 0.04
    scene.add(keyLight)
    const fill = new THREE.DirectionalLight(0xbcd7f0, 0.5)
    fill.position.set(-14, 9, -10)
    scene.add(fill)

    build()
    frame = window.requestAnimationFrame(animate)
  } catch {
    failed.value = true
  }
}

watch(
  () => [props.nodes, props.mode] as const,
  () => {
    if (renderer) build()
  },
  { deep: true },
)

onMounted(() => {
  init()
  if (host.value && typeof ResizeObserver !== 'undefined') {
    ro = new ResizeObserver(() => resize())
    ro.observe(host.value)
  }
  window.addEventListener('resize', resize)
  resize()
})

onBeforeUnmount(() => {
  window.cancelAnimationFrame(frame)
  window.removeEventListener('resize', resize)
  ro?.disconnect()
  ro = null
  tween = null
  disposeGroup()
  controls?.dispose()
  controls = null
  renderer?.dispose()
  renderer?.domElement.remove()
  renderer = null
  scene = null
  camera = null
})
</script>

<template>
  <div class="sky" :style="{ height: height || '380px' }">
    <div ref="stage" class="sky-stage">
      <div ref="host" class="sky-host"></div>

      <div v-if="failed" class="sky-fallback">
        当前环境不支持 WebGL，3D 掌握沙盘已隐藏；下方列表仍可查看完整数据。
      </div>
      <div v-else-if="!nodes.length" class="sky-fallback">暂无可视化数据</div>

      <template v-else>
        <div class="sky-chip">{{ summary }}</div>

        <div class="sky-tools">
          <button class="sky-tool" :class="{ active: viewMode === 'persp' }" type="button" @click="setView('persp')">
            透视视角
          </button>
          <button class="sky-tool" :class="{ active: viewMode === 'top' }" type="button" @click="setView('top')">
            俯瞰视角
          </button>
          <button class="sky-tool" type="button" title="回到默认视角" @click="resetView">重置</button>
        </div>

        <div class="sky-legend">
          <template v-if="mode === 'catalog'">
            <span><i class="dot" :style="{ background: '#2777b5' }"></i>柱高 = 题目数量</span>
            <span><i class="dot" :style="{ background: '#d9820f' }"></i>颜色 = 科目</span>
          </template>
          <template v-else>
            <span><i class="dot" :style="{ background: '#159a74' }"></i>掌握良好 ≥80</span>
            <span><i class="dot" :style="{ background: '#2f7fbf' }"></i>基本掌握 60~79</span>
            <span><i class="dot" :style="{ background: '#d0683c' }"></i>薄弱 &lt;60</span>
            <span><i class="dot" :style="{ background: '#c0ccd8' }"></i>未练习</span>
          </template>
          <span class="sky-hint">拖拽旋转 · 滚轮缩放 · 悬浮查看 · 点击进入</span>
        </div>

        <div v-if="tip" class="sky-tip" :style="{ left: tip.x + 'px', top: tip.y + 'px' }">
          <div class="st-title">{{ tip.node.name }}</div>
          <div v-if="tip.node.subjectName && tip.node.subjectName !== tip.node.name" class="st-sub">
            {{ tip.node.subjectName }}
          </div>

          <template v-if="mode === 'mastery'">
            <template v-if="Number(tip.node.totalCount ?? 0) > 0">
              <div class="st-line">
                掌握度 <b>{{ Math.round(Number(tip.node.masteryScore ?? 0)) }}%</b> · 正确率
                <b>{{ Math.round(Number(tip.node.accuracy ?? 0)) }}%</b>
              </div>
              <div class="st-line">
                已练 {{ tip.node.totalCount }} 次 · 答对 {{ tip.node.correctCount ?? 0 }} 次 · 题库
                {{ tip.node.questionCount ?? 0 }} 题
              </div>
            </template>
            <div v-else class="st-line">尚未练习 · 题库该知识点共 {{ tip.node.questionCount ?? 0 }} 题</div>
            <div class="st-foot">点击柱体，开始该知识点专项练习</div>
          </template>

          <template v-else>
            <div class="st-line">题目总数 <b>{{ tip.node.totalCount ?? 0 }}</b> 题</div>
            <div class="st-line">
              已上架 {{ tip.node.activeCount ?? 0 }} · 已下架 {{ tip.node.offlineCount ?? 0 }} · 上架率
              {{ Math.round(Number(tip.node.masteryScore ?? 0)) }}%
            </div>
            <div class="st-foot">点击柱体，查看该科目题目</div>
          </template>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.sky {
  width: 100%;
}
.sky-stage {
  position: relative;
  width: 100%;
  height: 100%;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid #dbe6f1;
  background: radial-gradient(120% 110% at 50% 0%, #f5f9fd 0%, #edf4fb 55%, #e4eef8 100%);
}
.sky-host {
  position: absolute;
  inset: 0;
}
.sky-host :deep(canvas) {
  display: block;
  width: 100%;
  height: 100%;
}
.sky-fallback {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  text-align: center;
  font-size: 13px;
  color: #5b7086;
}

.sky-chip {
  position: absolute;
  left: 14px;
  top: 12px;
  z-index: 2;
  padding: 5px 12px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  color: #1b3350;
  background: rgba(255, 255, 255, 0.82);
  border: 1px solid rgba(27, 94, 158, 0.14);
  backdrop-filter: blur(8px);
  box-shadow: 0 2px 8px rgba(27, 58, 87, 0.06);
  pointer-events: none;
}

.sky-tools {
  position: absolute;
  right: 12px;
  top: 10px;
  z-index: 3;
  display: inline-flex;
  gap: 2px;
  padding: 3px;
  border-radius: 9px;
  background: rgba(255, 255, 255, 0.82);
  border: 1px solid rgba(27, 94, 158, 0.14);
  backdrop-filter: blur(8px);
  box-shadow: 0 2px 8px rgba(27, 58, 87, 0.06);
}
.sky-tool {
  border: 0;
  background: transparent;
  padding: 4px 10px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 500;
  color: #44596e;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
  font-family: inherit;
}
.sky-tool:hover {
  background: rgba(27, 94, 158, 0.08);
  color: #1b3350;
}
.sky-tool.active {
  background: #1b5e9e;
  color: #fff;
}

.sky-legend {
  position: absolute;
  left: 12px;
  right: 12px;
  bottom: 10px;
  z-index: 2;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 14px;
  width: fit-content;
  max-width: calc(100% - 24px);
  padding: 6px 12px;
  border-radius: 9px;
  font-size: 11.5px;
  line-height: 1.5;
  color: #44596e;
  background: rgba(255, 255, 255, 0.82);
  border: 1px solid rgba(27, 94, 158, 0.12);
  backdrop-filter: blur(8px);
  pointer-events: none;
}
.sky-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  white-space: nowrap;
}
.sky-legend .dot {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  display: inline-block;
}
.sky-legend .sky-hint {
  color: #7a8ca0;
  border-left: 1px solid rgba(27, 94, 158, 0.16);
  padding-left: 12px;
}

.sky-tip {
  position: absolute;
  z-index: 5;
  pointer-events: none;
  width: max-content;
  max-width: 246px;
  padding: 10px 12px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.97);
  border: 1px solid #d6e3ef;
  box-shadow: 0 12px 28px rgba(27, 58, 87, 0.16);
  color: #33475b;
  font-size: 12px;
  line-height: 1.65;
}
.st-title {
  font-weight: 650;
  font-size: 13px;
  color: #101c2b;
  line-height: 1.4;
}
.st-sub {
  font-size: 11.5px;
  color: #1b5e9e;
  margin-bottom: 3px;
}
.st-line {
  color: #44596e;
}
.st-line b {
  color: #101c2b;
  font-weight: 650;
}
.st-foot {
  margin-top: 5px;
  padding-top: 5px;
  border-top: 1px dashed #dbe6f1;
  font-size: 11px;
  color: #c9651f;
}

@media (max-width: 640px) {
  .sky-legend .sky-hint {
    border-left: 0;
    padding-left: 0;
  }
  .sky-tools {
    top: auto;
    bottom: 46px;
    right: 10px;
  }
}
</style>
