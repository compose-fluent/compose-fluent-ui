// Minimal C projection of Windows.UI.Composition from Windows.UI.winmd.
// Desktop and drawing interop use windows.ui.composition[.desktop].interop.h.
// Keep this subset local so Zig builds on non-Windows hosts need no Windows SDK.
#pragma once
#include <d3d11.h>

typedef IUnknown *Obj;
typedef struct { float x, y; } Vec2;
typedef struct { float x, y, z; } Vec3;
typedef struct { BYTE a, r, g, b; } Color;
typedef struct { DWORD size; int threadType, apartment; } QueueOptions;
typedef HRESULT (WINAPI *CreateQueueController)(QueueOptions, Obj *);
static inline HRESULT compShutdownQueueAsync(Obj controller, Obj *action) {
    return ((HRESULT (WINAPI *)(Obj, Obj *))(*(void ***)controller)[7])(controller, action);
}
__declspec(dllimport) HRESULT WINAPI RoInitialize(int);
__declspec(dllimport) void WINAPI RoUninitialize(void);
__declspec(dllimport) HRESULT WINAPI WindowsCreateString(const WCHAR *, UINT, void **);
__declspec(dllimport) HRESULT WINAPI WindowsDeleteString(void *);
__declspec(dllimport) HRESULT WINAPI RoActivateInstance(void *, Obj *);

// WinRT methods are typed (not variadic) so floating point and vector
// arguments use the correct registers on both x64 and ARM64.

static const GUID iidICompositor = {0xb403ca50,0x7f8c,0x4e83,{0x98,0x5f,0xcc,0x45,0x06,0x00,0x36,0xd8}};
static inline HRESULT compCreateColorBrush(Obj o, Color a, Obj* b) {
    return ((HRESULT (WINAPI *)(Obj, Color, Obj*))(*(void ***)o)[8])(o, a, b);
}
static inline HRESULT compCreateContainerVisual(Obj o, Obj* a) {
    return ((HRESULT (WINAPI *)(Obj, Obj*))(*(void ***)o)[9])(o, a);
}
static inline HRESULT compCreateSpriteVisual(Obj o, Obj* a) {
    return ((HRESULT (WINAPI *)(Obj, Obj*))(*(void ***)o)[22])(o, a);
}
static inline HRESULT compCreateSurfaceBrush(Obj o, Obj a, Obj* b) {
    return ((HRESULT (WINAPI *)(Obj, Obj, Obj*))(*(void ***)o)[24])(o, a, b);
}

static const GUID iidICompositor2 = {0x735081dc,0x5e24,0x45da,{0xa3,0x8f,0xe3,0x2c,0xc3,0x49,0xa9,0xa0}};
static inline HRESULT compCreateDropShadow(Obj o, Obj* a) {
    return ((HRESULT (WINAPI *)(Obj, Obj*))(*(void ***)o)[10])(o, a);
}

static const GUID iidICompositor3 = {0xc9dd8ef0,0x6eb1,0x4e3c,{0xa6,0x58,0x67,0x5d,0x9c,0x64,0xd4,0xab}};
static inline HRESULT compCreateHostBackdropBrush(Obj o, Obj* a) {
    return ((HRESULT (WINAPI *)(Obj, Obj*))(*(void ***)o)[6])(o, a);
}

static const GUID iidICompositor5 = {0x48ea31ad,0x7fcd,0x4076,{0xa7,0x9c,0x90,0xcc,0x4b,0x85,0x2c,0x9b}};
static inline HRESULT compCreateRoundedRectangleGeometry(Obj o, Obj* a) {
    return ((HRESULT (WINAPI *)(Obj, Obj*))(*(void ***)o)[20])(o, a);
}
static inline HRESULT compCreateShapeVisual(Obj o, Obj* a) {
    return ((HRESULT (WINAPI *)(Obj, Obj*))(*(void ***)o)[21])(o, a);
}
static inline HRESULT compCreateSpriteShape(Obj o, Obj a, Obj* b) {
    return ((HRESULT (WINAPI *)(Obj, Obj, Obj*))(*(void ***)o)[23])(o, a, b);
}

static const GUID iidICompositor6 = {0x7a38b2bd,0xcec8,0x4eeb,{0x83,0x0f,0xd8,0xd0,0x7a,0xed,0xeb,0xc3}};
static inline HRESULT compCreateGeometricClip(Obj o, Obj a, Obj* b) {
    return ((HRESULT (WINAPI *)(Obj, Obj, Obj*))(*(void ***)o)[7])(o, a, b);
}

static const GUID iidICompositionBrush = {0xab0d7608,0x30c0,0x40e9,{0xb5,0x68,0xb6,0x0a,0x6b,0xd1,0xfb,0x46}};

static const GUID iidICompositionGeometry = {0xe985217c,0x6a17,0x4207,{0xab,0xd8,0x5f,0xd3,0xdd,0x61,0x2a,0x9d}};

static const GUID iidICompositionShadow = {0x329e52e2,0x4335,0x49cc,{0xb1,0x4a,0x37,0x78,0x2d,0x10,0xf0,0xc4}};

static const GUID iidICompositionClip = {0x1ccd2a52,0xcfc7,0x4ace,{0x99,0x83,0x14,0x6b,0xb8,0xeb,0x6a,0x3c}};

static const GUID iidICompositionSurface = {0x1527540d,0x42c7,0x47a6,{0xa4,0x08,0x66,0x8f,0x79,0xa9,0x0d,0xfb}};

static const GUID iidICompositionShape = {0xb47ce2f7,0x9a88,0x42c4,{0x9e,0x87,0x2e,0x50,0x0c,0xa8,0x68,0x8c}};

static const GUID iidICompositionTarget = {0xa1bea8ba,0xd726,0x4663,{0x81,0x29,0x6b,0x5e,0x79,0x27,0xff,0xa6}};
static inline HRESULT compSetRoot(Obj o, Obj a) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[7])(o, a);
}

static const GUID iidIContainerVisual = {0x02f6bc74,0xed20,0x4773,{0xaf,0xe6,0xd4,0x9b,0x4a,0x93,0xdb,0x32}};
static inline HRESULT compGetChildren(Obj o, Obj* a) {
    return ((HRESULT (WINAPI *)(Obj, Obj*))(*(void ***)o)[6])(o, a);
}

static const GUID iidIVisualCollection = {0x8b745505,0xfd3e,0x4a98,{0x84,0xa8,0xe9,0x49,0x46,0x8c,0x6b,0xcb}};
static inline HRESULT compInsertAtTop(Obj o, Obj a) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[9])(o, a);
}

static const GUID iidIVisual = {0x117e202d,0xa859,0x4c89,{0x87,0x3b,0xc2,0xaa,0x56,0x67,0x88,0xe3}};
static inline HRESULT compSetClip(Obj o, Obj a) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[15])(o, a);
}
static inline HRESULT compSetOffset(Obj o, Vec3 a) {
    return ((HRESULT (WINAPI *)(Obj, Vec3))(*(void ***)o)[21])(o, a);
}
static inline HRESULT compSetOpacity(Obj o, float a) {
    return ((HRESULT (WINAPI *)(Obj, float))(*(void ***)o)[23])(o, a);
}
static inline HRESULT compSetSize(Obj o, Vec2 a) {
    return ((HRESULT (WINAPI *)(Obj, Vec2))(*(void ***)o)[36])(o, a);
}

static const GUID iidISpriteVisual = {0x08e05581,0x1ad1,0x4f97,{0x97,0x57,0x40,0x2d,0x76,0xe4,0x23,0x3b}};
static inline HRESULT compSetBrush(Obj o, Obj a) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[7])(o, a);
}

static const GUID iidISpriteVisual2 = {0x588c9664,0x997a,0x4850,{0x91,0xfe,0x53,0xcb,0x58,0xf8,0x1c,0xe9}};
static inline HRESULT compSetShadow(Obj o, Obj a) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[7])(o, a);
}

static const GUID iidIDropShadow = {0xcb977c07,0xa154,0x4851,{0x85,0xe7,0xa8,0x92,0x4c,0x84,0xfa,0xd8}};
static inline HRESULT compSetBlurRadius(Obj o, float a) {
    return ((HRESULT (WINAPI *)(Obj, float))(*(void ***)o)[7])(o, a);
}
static inline HRESULT compSetShadowMask(Obj o, Obj a) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[11])(o, a);
}
static inline HRESULT compSetShadowOffset(Obj o, Vec3 a) {
    return ((HRESULT (WINAPI *)(Obj, Vec3))(*(void ***)o)[13])(o, a);
}
static inline HRESULT compSetShadowOpacity(Obj o, float a) {
    return ((HRESULT (WINAPI *)(Obj, float))(*(void ***)o)[15])(o, a);
}

static const GUID iidICompositorWithVisualSurface = {0xcfa1658b,0x0123,0x4551,{0x88,0x91,0x89,0xbd,0xcc,0x40,0x32,0x2b}};
static inline HRESULT compCreateVisualSurface(Obj o, Obj* a) {
    return ((HRESULT (WINAPI *)(Obj, Obj*))(*(void ***)o)[6])(o, a);
}

static const GUID iidICompositionVisualSurface = {0xb224d803,0x4f6e,0x4a3f,{0x8c,0xae,0x3d,0xc1,0xcd,0xa7,0x4f,0xc6}};
static inline HRESULT compSetSourceVisual(Obj o, Obj a) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[7])(o, a);
}
static inline HRESULT compSetSourceSize(Obj o, Vec2 a) {
    return ((HRESULT (WINAPI *)(Obj, Vec2))(*(void ***)o)[11])(o, a);
}

static const GUID iidICompositionRoundedRectangleGeometry = {0x8770c822,0x1d50,0x4b8b,{0xb0,0x13,0x7c,0x9a,0x0e,0x46,0x93,0x5f}};
static inline HRESULT compSetCornerRadius(Obj o, Vec2 a) {
    return ((HRESULT (WINAPI *)(Obj, Vec2))(*(void ***)o)[7])(o, a);
}
static inline HRESULT compSetGeometryOffset(Obj o, Vec2 a) {
    return ((HRESULT (WINAPI *)(Obj, Vec2))(*(void ***)o)[9])(o, a);
}
static inline HRESULT compSetGeometrySize(Obj o, Vec2 a) {
    return ((HRESULT (WINAPI *)(Obj, Vec2))(*(void ***)o)[11])(o, a);
}

static const GUID iidICompositionSpriteShape = {0x401b61bb,0x0007,0x4363,{0xb1,0xf3,0x6b,0xcc,0x00,0x3f,0xb8,0x3e}};
static inline HRESULT compSetFillBrush(Obj o, Obj a) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[7])(o, a);
}
static inline HRESULT compSetStrokeBrush(Obj o, Obj a) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[13])(o, a);
}
static inline HRESULT compSetStrokeThickness(Obj o, float a) {
    return ((HRESULT (WINAPI *)(Obj, float))(*(void ***)o)[28])(o, a);
}

static const GUID iidIShapeVisual = {0xf2bd13c3,0xba7e,0x4b0f,{0x91,0x26,0xff,0xb7,0x53,0x6b,0x81,0x76}};
static inline HRESULT compGetShapes(Obj o, Obj* a) {
    return ((HRESULT (WINAPI *)(Obj, Obj*))(*(void ***)o)[6])(o, a);
}

static const GUID iidICompositionGraphicsDevice = {0xfb22c6e1,0x80a2,0x4667,{0x99,0x36,0xdb,0xea,0xf6,0xee,0xfe,0x95}};
static inline HRESULT compCreateDrawingSurface(Obj o, Vec2 a, int b, int c, Obj* d) {
    return ((HRESULT (WINAPI *)(Obj, Vec2, int, int, Obj*))(*(void ***)o)[6])(o, a, b, c, d);
}

static const GUID iidICompositionDrawingSurface2 = {0xfad0e88b,0xe354,0x44e8,{0x8e,0x3d,0xc4,0x88,0x0d,0x5a,0x21,0x3f}};
static inline HRESULT compResizeSurface(Obj o, SIZE a) {
    return ((HRESULT (WINAPI *)(Obj, SIZE))(*(void ***)o)[7])(o, a);
}

static const GUID iidICompositorDesktopInterop = {0x29e691fa,0x4567,0x4dca,{0xb3,0x19,0xd0,0xf2,0x07,0xeb,0x68,0x07}};
static inline HRESULT compCreateDesktopWindowTarget(Obj o, HWND a, BOOL b, Obj* c) {
    return ((HRESULT (WINAPI *)(Obj, HWND, BOOL, Obj*))(*(void ***)o)[3])(o, a, b, c);
}

static const GUID iidICompositorInterop = {0x25297d5c,0x3ad4,0x4c9c,{0xb5,0xcf,0xe3,0x6a,0x38,0x51,0x23,0x30}};
static inline HRESULT compCreateGraphicsDevice(Obj o, Obj a, Obj* b) {
    return ((HRESULT (WINAPI *)(Obj, Obj, Obj*))(*(void ***)o)[5])(o, a, b);
}

static const GUID iidICompositionDrawingSurfaceInterop = {0xfd04e6e3,0xfe0c,0x4c3c,{0xab,0x19,0xa0,0x76,0x01,0xa5,0x76,0xee}};
static inline HRESULT compBeginDraw(Obj o, RECT* a, const GUID* b, Obj* c, POINT* d) {
    return ((HRESULT (WINAPI *)(Obj, RECT*, const GUID*, Obj*, POINT*))(*(void ***)o)[3])(o, a, b, c, d);
}
static inline HRESULT compEndDraw(Obj o) {
    return ((HRESULT (WINAPI *)(Obj))(*(void ***)o)[4])(o);
}

static const GUID iidIDXGISurface = {0xcafcb56c,0x6ac3,0x4889,{0xbf,0x47,0x9e,0x23,0xbb,0xd2,0x60,0xec}};

static const GUID iidID3D11Texture2D = {0x6f15aaf2,0xd208,0x4e89,{0x9a,0xb4,0x48,0x95,0x35,0xd3,0x4f,0x9c}};

static const GUID iidIClosable = {0x30d5a829,0x7fa4,0x4026,{0x83,0xbb,0xd7,0x5b,0xae,0x4e,0xa9,0x9e}};
static inline HRESULT compClose(Obj o) {
    return ((HRESULT (WINAPI *)(Obj))(*(void ***)o)[6])(o);
}

// IVector<CompositionShape>::Append
static inline HRESULT compAppendShape(Obj o, Obj shape) {
    return ((HRESULT (WINAPI *)(Obj, Obj))(*(void ***)o)[13])(o, shape);
}
