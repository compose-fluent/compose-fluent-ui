// Runs on the HWND's AWT thread. No WinRT object crosses into Compose.
#pragma once
#include "composition_abi.h"
#include <math.h>

typedef struct {
    unsigned owners, generation;
    Obj queue, compositor, desktop, graphics;
    ID3D11Device *device;
    ID3D11DeviceContext *context;
} PopupDevice;

typedef struct {
    HWND blurWindow;
    Obj target, root, caster, mask, background, shape, content, inner, stroke, drawing, resize;
    int width, height, margin;
    unsigned generation;
    UINT dpi;
    BYTE opacity;
    BOOL dark;
    float edge;
} PopupVisual;

typedef struct {
    int x, y, width, height, stride, top, bottom;
    const BYTE *pixels;
    // Native state to carry over if this frame has to switch to a layered HWND.
    BOOL dark;
    BYTE opacity;
} PopupFrame;

// The Windows dispatcher and the GPU device are shared by popups on the same
// AWT thread. The individual DesktopWindowTargets live only as long as their HWND.
static _Thread_local PopupDevice gpu;
static void drop(Obj value) {
    if (value) value->lpVtbl->Release(value);
}
static HRESULT query(Obj value, const GUID *iid, Obj *out) {
    return value->lpVtbl->QueryInterface(value, iid, (void **)out);
}
static void closeObject(Obj value) {
    Obj closable = NULL;
    if (value && SUCCEEDED(query(value, &iidIClosable, &closable))) {
        compClose(closable);
        drop(closable);
    }
    drop(value);
}

#ifdef POPUP_DIAGNOSTICS
#include <stdio.h>
#define CHECK(call) do { hr = (call); if (FAILED(hr)) { fprintf(stderr, "%s: %08lx\n", #call, (unsigned long)hr); goto done; } } while(0)
#else
#define CHECK(call) do { hr = (call); if (FAILED(hr)) goto done; } while(0)
#endif
#define Q(value, type, out) CHECK(query(value, &iid##type, &(out)))

static void releaseGraphics(void) {
    drop(gpu.graphics);
    drop((Obj)gpu.context);
    drop((Obj)gpu.device);
    gpu.graphics = NULL;
    gpu.context = NULL;
    gpu.device = NULL;
}

static void releasePopupDevice(void) {
    releaseGraphics();
    drop(gpu.desktop);
    closeObject(gpu.compositor);
    Obj action = NULL;
    compShutdownQueueAsync(gpu.queue, &action);
    drop(action);
    drop(gpu.queue);
    gpu = (PopupDevice){0};
    RoUninitialize();
}

// Older Windows 10 builds lack this export. Resolve on first use and keep
// CoreMessaging loaded while asynchronous dispatcher shutdown can still run.
static BOOL CALLBACK loadCoreMessaging(INIT_ONCE *once, void *arg, void **module) {
    *module = LoadLibraryExW(L"CoreMessaging.dll", NULL, LOAD_LIBRARY_SEARCH_SYSTEM32);
    return *module != NULL;
}

static HRESULT ensurePopupDevice(void) {
    if (gpu.graphics) {
        if (SUCCEEDED(gpu.device->lpVtbl->GetDeviceRemovedReason(gpu.device))) return S_OK;
        releaseGraphics();
    }
    HRESULT hr;
    Obj interop = NULL;
    void *name = NULL;
    if (!gpu.queue) {
        CHECK(RoInitialize(0)); // STA
        QueueOptions options = {sizeof(options), 2, 0}; // current thread, existing apartment
        static INIT_ONCE once = INIT_ONCE_STATIC_INIT;
        void *core = NULL;
        InitOnceExecuteOnce(&once, loadCoreMessaging, NULL, &core);
        CreateQueueController create = core ? (CreateQueueController)GetProcAddress((HMODULE)core,
            "CreateDispatcherQueueController") : NULL;
        hr = create ? create(options, &gpu.queue) : E_NOTIMPL;
        if (FAILED(hr)) { RoUninitialize(); return hr; }
    }
    if (!gpu.compositor) {
        static const WCHAR className[] = L"Windows.UI.Composition.Compositor";
        CHECK(WindowsCreateString(className, ARRAYSIZE(className) - 1, &name));
        CHECK(RoActivateInstance(name, &gpu.compositor));
    }
    if (!gpu.desktop) Q(gpu.compositor, ICompositorDesktopInterop, gpu.desktop);
    Q(gpu.compositor, ICompositorInterop, interop);
    hr = D3D11CreateDevice(NULL, D3D_DRIVER_TYPE_HARDWARE, NULL, D3D11_CREATE_DEVICE_BGRA_SUPPORT,
        NULL, 0, D3D11_SDK_VERSION, &gpu.device, NULL, &gpu.context);
    // Hyper-V and remote sessions may only expose the software adapter.
    if (FAILED(hr)) CHECK(D3D11CreateDevice(NULL, D3D_DRIVER_TYPE_WARP, NULL, D3D11_CREATE_DEVICE_BGRA_SUPPORT,
        NULL, 0, D3D11_SDK_VERSION, &gpu.device, NULL, &gpu.context));
    CHECK(compCreateGraphicsDevice(interop, (Obj)gpu.device, &gpu.graphics));
    ++gpu.generation;
done:
    if (name) WindowsDeleteString(name);
    drop(interop);
    if (FAILED(hr)) releaseGraphics();
    return hr;
}

static void destroyPopupVisual(PopupVisual *v) {
    if (!v) return;
    if (v->blurWindow) DestroyWindow(v->blurWindow);
    if (v->target) compSetRoot(v->target, NULL);
    closeObject(v->target);
    drop(v->drawing);
    closeObject(v->resize);
    drop(v->inner);
    drop(v->stroke);
    drop(v->caster);
    drop(v->mask);
    drop(v->background);
    drop(v->shape);
    drop(v->content);
    closeObject(v->root);
    free(v);
}

static HRESULT addShape(Obj factory, Obj shapes, Obj geometry, Obj fill, Obj stroke, float edge) {
    HRESULT hr;
    Obj path = NULL, sprite = NULL, shape = NULL, brush = NULL;
    Q(geometry, ICompositionGeometry, path);
    CHECK(compCreateSpriteShape(factory, path, &sprite));
    if (fill) {
        Q(fill, ICompositionBrush, brush);
        CHECK(compSetFillBrush(sprite, brush));
    }
    if (stroke) {
        Q(stroke, ICompositionBrush, brush);
        CHECK(compSetStrokeBrush(sprite, brush));
        CHECK(compSetStrokeThickness(sprite, edge));
    }
    Q(sprite, ICompositionShape, shape);
    CHECK(compAppendShape(shapes, shape));
done:
    drop(brush); drop(shape); drop(sprite); drop(path);
    return hr;
}

static HRESULT createPopupSurface(PopupVisual *v, Obj factory, Obj children) {
    HRESULT hr;
    Obj surface = NULL, source = NULL, paint = NULL, brush = NULL, sprite = NULL;
    Obj geometry = NULL, clip = NULL, base = NULL;
    CHECK(compCreateDrawingSurface(gpu.graphics, (Vec2){1, 1}, DXGI_FORMAT_B8G8R8A8_UNORM, 1, &surface));
    Q(surface, ICompositionDrawingSurfaceInterop, v->drawing);
    Q(surface, ICompositionDrawingSurface2, v->resize);
    Q(surface, ICompositionSurface, source);
    CHECK(compCreateSurfaceBrush(gpu.compositor, source, &paint));
    Q(paint, ICompositionBrush, brush);
    CHECK(compCreateSpriteVisual(gpu.compositor, &sprite));
    CHECK(compSetBrush(sprite, brush));
    Q(sprite, IVisual, v->content);
    Q(v->inner, ICompositionGeometry, geometry);
    CHECK(compCreateGeometricClip(factory, geometry, &clip));
    Q(clip, ICompositionClip, base);
    CHECK(compSetClip(v->content, base));
    CHECK(compInsertAtTop(children, v->content));
done:
    drop(base); drop(clip); drop(geometry); drop(sprite); drop(brush);
    drop(paint); drop(source); drop(surface);
    return hr;
}

static HRESULT setPopupShadow(PopupVisual *v, Obj factory, Obj children, float blur, BOOL dark) {
    HRESULT hr;
    Obj shadow = NULL, sprite = NULL, caster = NULL, base = NULL;
    Obj surfaces = NULL, source = NULL, paint = NULL, brush = NULL;
    Q(gpu.compositor, ICompositorWithVisualSurface, surfaces);
    CHECK(compCreateVisualSurface(surfaces, &v->mask));
    CHECK(compSetSourceVisual(v->mask, v->shape));
    Q(v->mask, ICompositionSurface, source);
    CHECK(compCreateSurfaceBrush(gpu.compositor, source, &paint));
    Q(paint, ICompositionBrush, brush);
    CHECK(compCreateDropShadow(factory, &shadow));
    CHECK(compSetShadowMask(shadow, brush));
    CHECK(compSetBlurRadius(shadow, blur));
    CHECK(compSetShadowOffset(shadow, (Vec3){0, blur / 2, 0}));
    CHECK(compSetShadowOpacity(shadow, dark ? .26f : .14f));
    CHECK(compCreateSpriteVisual(gpu.compositor, &sprite));
    Q(sprite, ISpriteVisual2, caster);
    Q(shadow, ICompositionShadow, base);
    CHECK(compSetShadow(caster, base));
    Q(sprite, IVisual, v->caster);
    CHECK(compInsertAtTop(children, v->caster));
done:
    drop(brush); drop(paint); drop(source); drop(surfaces);
    drop(base); drop(caster); drop(sprite); drop(shadow);
    return hr;
}

static PopupVisual *createPopupVisual(HWND hwnd, HWND owner, BOOL menu, BOOL dark, BOOL legacy) {
    HRESULT hr;
    Obj desktop = NULL, effects = NULL, host = NULL, shapes = NULL, clips = NULL;
    Obj layer = NULL, container = NULL, children = NULL, visual = NULL, list = NULL;
    Obj backSprite = NULL, backBrush = NULL, clip = NULL, clipBase = NULL, path = NULL;
    Obj backdrop = NULL, tint = NULL, border = NULL;
    PopupVisual *v = calloc(1, sizeof(*v));
    if (!v) return NULL;
    v->dark = dark;
    v->opacity = 255;
    v->dpi = GetDpiForWindow(owner);
    float scale = v->dpi / 96.f;
    float blur = (menu ? 16.f : 8.f) * scale;
    float radius = legacy ? 0 : (menu ? 8.f : 4.f) * scale;
    v->edge = ceilf(scale);
    v->margin = (int)ceilf(blur * 2);
    BOOL enabled = TRUE;
    CHECK(ensurePopupDevice());
    v->generation = gpu.generation;
    if (!legacy) {
        CHECK(DwmSetWindowAttribute(hwnd, 17, &enabled, sizeof(enabled))); // DWMWA_USE_HOSTBACKDROPBRUSH
    }
    CHECK(compCreateDesktopWindowTarget(gpu.desktop, hwnd, TRUE, &desktop));
    Q(desktop, ICompositionTarget, v->target);
    Q(gpu.compositor, ICompositor2, effects);
    Q(gpu.compositor, ICompositor5, shapes);
    Q(gpu.compositor, ICompositor6, clips);
    CHECK(compCreateContainerVisual(gpu.compositor, &layer));
    Q(layer, IVisual, v->root);
    CHECK(compSetOffset(v->root, (Vec3){v->margin, v->margin, 0}));
    Q(layer, IContainerVisual, container);
    CHECK(compGetChildren(container, &children));
    CHECK(compCreateShapeVisual(shapes, &visual));
    Q(visual, IVisual, v->shape);
    CHECK(compGetShapes(visual, &list));
    CHECK(compCreateRoundedRectangleGeometry(shapes, &v->inner));
    CHECK(compCreateRoundedRectangleGeometry(shapes, &v->stroke));
    // Match Fluent's InnerBorderShape. Reserve a full, pixel-aligned stroke
    // for the border. Neither the host blur nor the tint should run under it.
    float innerRadius = fmaxf(0, radius - v->edge);
    CHECK(compSetGeometryOffset(v->inner, (Vec2){v->edge, v->edge}));
    CHECK(compSetCornerRadius(v->inner, (Vec2){innerRadius, innerRadius}));
    // Composition centres the stroke on its path.
    float half = v->edge / 2;
    CHECK(compSetGeometryOffset(v->stroke, (Vec2){half, half}));
    float strokeRadius = fmaxf(0, radius - half);
    CHECK(compSetCornerRadius(v->stroke, (Vec2){strokeRadius, strokeRadius}));
    if (!legacy) {
        Q(gpu.compositor, ICompositor3, host);
        CHECK(compCreateHostBackdropBrush(host, &backdrop));
        CHECK(compCreateSpriteVisual(gpu.compositor, &backSprite));
        Q(backdrop, ICompositionBrush, backBrush);
        CHECK(compSetBrush(backSprite, backBrush));
        Q(backSprite, IVisual, v->background);
        Q(v->inner, ICompositionGeometry, path);
        CHECK(compCreateGeometricClip(clips, path, &clip));
        Q(clip, ICompositionClip, clipBase);
        CHECK(compSetClip(v->background, clipBase));
    }

    Color color = dark ? (Color){179,44,44,44} : (Color){196,255,255,255};
    CHECK(compCreateColorBrush(gpu.compositor, color, &tint));
    CHECK(addShape(shapes, list, v->inner, tint, NULL, 0));
    Color stroke = {dark ? 51 : 15, 0, 0, 0};
    CHECK(compCreateColorBrush(gpu.compositor, stroke, &border));
    CHECK(addShape(shapes, list, v->stroke, NULL, border, v->edge));
    BOOL shadows = FALSE;
    if (SystemParametersInfoW(SPI_GETDROPSHADOW, 0, &shadows, 0) && shadows)
        CHECK(setPopupShadow(v, effects, children, blur, dark));
    if (v->background) CHECK(compInsertAtTop(children, v->background));
    CHECK(compInsertAtTop(children, v->shape));
    CHECK(createPopupSurface(v, clips, children));
    CHECK(compSetRoot(v->target, v->root));
done:
    drop(clipBase); drop(clip); drop(path); drop(backBrush); drop(backSprite);
    drop(border); drop(tint); drop(backdrop); drop(list); drop(visual);
    drop(children); drop(container); drop(layer); drop(clips); drop(shapes);
    drop(host); drop(effects); drop(desktop);
    if (FAILED(hr)) { destroyPopupVisual(v); return NULL; }
    return v;
}

static HRESULT drawPopupVisual(PopupVisual *v, const PopupFrame *frame) {
    // Another window may have recreated the device while this popup was open.
    if (!gpu.context || gpu.generation != v->generation) return E_FAIL;
    HRESULT hr;
    int w = frame->width, h = frame->height;
    BOOL resized = w != v->width || h != v->height;
    if (resized) {
        Vec2 size = {w, h};
        CHECK(compResizeSurface(v->resize, (SIZE){w, h}));
        CHECK(compSetSize(v->root, size));
        if (v->caster) {
            CHECK(compSetSourceSize(v->mask, size));
            CHECK(compSetSize(v->caster, size));
        }
        if (v->background) CHECK(compSetSize(v->background, size));
        CHECK(compSetSize(v->shape, size));
        CHECK(compSetSize(v->content, size));
        CHECK(compSetGeometrySize(v->inner, (Vec2){fmaxf(0, w - 2 * v->edge), fmaxf(0, h - 2 * v->edge)}));
        CHECK(compSetGeometrySize(v->stroke, (Vec2){fmaxf(0, w - v->edge), fmaxf(0, h - v->edge)}));
        v->width = w;
        v->height = h;
    }
    // The compositor can return a subregion of a texture atlas. Respect its
    // destination offset even when updating just one highlighted menu row.
    RECT rect = {0, resized ? 0 : frame->top, w, resized ? h : frame->bottom};
    POINT origin;
    Obj surface = NULL, texture = NULL;
    CHECK(compBeginDraw(v->drawing, &rect, &iidIDXGISurface, &surface, &origin));
    hr = query(surface, &iidID3D11Texture2D, &texture);
    if (SUCCEEDED(hr)) {
        D3D11_BOX box = {origin.x, origin.y, 0, origin.x + w, origin.y + rect.bottom - rect.top, 1};
        gpu.context->lpVtbl->UpdateSubresource(gpu.context, (ID3D11Resource *)texture, 0, &box,
            frame->pixels + (size_t)rect.top * frame->stride, frame->stride, 0);
        drop(texture);
    }
    drop(surface);
    HRESULT end = compEndDraw(v->drawing);
    if (SUCCEEDED(hr)) hr = end;
done:
    return hr;
}
#undef Q
#undef CHECK
