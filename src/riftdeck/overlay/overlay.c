#include "overlay.h"
RDOverlayContext rd_overlay_context(RDOverlayStage stage, int menu, int automap, int demo)
{
    if (stage == RD_STAGE_LOADING) return RD_CONTEXT_SUSPENDED;
    if (menu) return RD_CONTEXT_MENU;
    if (stage == RD_STAGE_INTRO || demo) return RD_CONTEXT_INTRO;
    if (stage == RD_STAGE_INTERMISSION) return RD_CONTEXT_INTERMISSION;
    if (stage == RD_STAGE_LEVEL) return automap ? RD_CONTEXT_AUTOMAP : RD_CONTEXT_GAMEPLAY;
    return RD_CONTEXT_SUSPENDED;
}
#include <math.h>

static float bound(float x, float lo, float hi) { return x < lo ? lo : x > hi ? hi : x; }
RDOverlayCircle rd_overlay_menu_circle(int control, float width, float height, float x, float y, float scale)
{
    RDOverlayCircle c = {0,0,0};
    if (control<0 || control>2 || !isfinite(width) || !isfinite(height) || width<=0 || height<=0) return c;
    float unit=(width<height?width:height)*.12f;
    const float dx[]={1.35f,-1.2f,-2.8f}, dy[]={-1.35f,-1.25f,-1.25f}, factor[]={1,.7f,.6f};
    c.radius=unit*factor[control]*bound(isfinite(scale)?scale:1,.5f,2);
    c.x=x<0 || !isfinite(x) ? (control==0?unit*dx[control]:width+unit*dx[control]) : bound(x,0,1)*width;
    c.y=y<0 || !isfinite(y) ? height+unit*dy[control] : bound(y,0,1)*height;
    c.x=bound(c.x,c.radius,width-c.radius);c.y=bound(c.y,c.radius,height-c.radius);
    return c;
}
int rd_overlay_menu_hit_layout(float x,float y,const RDOverlayCircle circles[3],const int enabled[3])
{
    if(!circles || !enabled || !isfinite(x) || !isfinite(y)) return RD_MENU_NONE;
    for(int i=0;i<3;i++) { float dx=x-circles[i].x,dy=y-circles[i].y,r=circles[i].radius;
        if(enabled[i] && r>0 && dx*dx+dy*dy<=r*r) return i+1; }
    return RD_MENU_NONE;
}
int rd_overlay_menu_direction_circle(float x,float y,RDOverlayCircle c)
{
    if(!isfinite(x)||!isfinite(y)||!isfinite(c.x)||!isfinite(c.y)||!isfinite(c.radius)||c.radius<=0) return RD_MENU_NEUTRAL;
    float dx=x-c.x,dy=y-c.y;
    if(dx*dx+dy*dy<c.radius*c.radius*.04f) return RD_MENU_NEUTRAL;
    return fabsf(dx)>fabsf(dy)?(dx<0?RD_MENU_LEFT:RD_MENU_RIGHT):(dy<0?RD_MENU_UP:RD_MENU_DOWN);
}
int rd_overlay_menu_hit(float x, float y, float width, float height)
{
    RDOverlayCircle circles[3]; int enabled[3]={1,1,1};
    for(int i=0;i<3;i++) circles[i]=rd_overlay_menu_circle(i,width,height,-1,-1,1);
    return rd_overlay_menu_hit_layout(x,y,circles,enabled);
}
int rd_overlay_menu_direction(float x, float y, float width, float height)
{
    return rd_overlay_menu_direction_circle(x,y,rd_overlay_menu_circle(0,width,height,-1,-1,1));
}
int rd_overlay_gameplay_allowed(RDOverlayContext context, int enabled, int visibility, int controllers)
{
    return context == RD_CONTEXT_GAMEPLAY && enabled && visibility != 2 && !(visibility == 0 && controllers > 0);
}
int rd_overlay_controls_visible(RDOverlayContext context, int enabled, int visibility, int controllers)
{
    return rd_overlay_gameplay_allowed(context, enabled, visibility, controllers) && visibility != 3;
}
void rd_overlay_controller_count(RDOverlayControllerState *state, unsigned controllers)
{
    state->controllers = controllers;
    if (!controllers) state->active = 0;
}
void rd_overlay_controller_activity(RDOverlayControllerState *state)
{
    if (state->controllers) state->active = 1;
}
void rd_overlay_touch_activity(RDOverlayControllerState *state) { state->active = 0; }
int rd_overlay_active_controllers(const RDOverlayControllerState *state)
{
    return state->controllers ? 1 : 0;
}
float rd_overlay_strafe(float x, float centre, float half_width, float deadzone)
{
    if (!isfinite(x) || !isfinite(centre) || !isfinite(half_width) || half_width <= 0 || !isfinite(deadzone)) return 0;
    float value = bound((x - centre) / half_width, -1, 1), magnitude = fabsf(value);
    deadzone = bound(deadzone, 0, .85f);
    return magnitude <= deadzone ? 0 : copysignf((magnitude - deadzone) / (1 - deadzone), value);
}
int rd_overlay_bar_contains(float x, float y, float cx, float cy, float radius)
{
    if (!isfinite(x) || !isfinite(y) || !isfinite(cx) || !isfinite(cy) || !isfinite(radius) || radius <= 0) return 0;
    float half_height = radius * .32f, dx = fabsf(x - cx), dy = y - cy;
    float end = radius - half_height;
    if (dx <= end) return fabsf(dy) <= half_height;
    dx -= end;
    return dx * dx + dy * dy <= half_height * half_height;
}
RDOverlayCircle rd_overlay_centre(RDOverlayLayout l, float x, float y, float width, float height, float unit)
{
    RDOverlayCircle c;
    float w = width > 0 ? width : 1, h = height > 0 ? height : 1;
    c.radius = bound(unit * l.radius * l.scale, 0, (w < h ? w : h) * 0.5f);
    c.x = bound(x + l.x * w, x + c.radius, x + w - c.radius);
    c.y = bound(y + l.y * h, y + c.radius, y + h - c.radius);
    return c;
}
int rd_overlay_layout_valid(const RDOverlayCircle *circles, int count)
{
    for (int i = 0; i < count; ++i) for (int j = i + 1; j < count; ++j) {
        float dx = circles[i].x - circles[j].x, dy = circles[i].y - circles[j].y;
        float sum = circles[i].radius + circles[j].radius;
        if (dx * dx + dy * dy < sum * sum * 0.5625f) return 0;
    }
    return 1;
}
float rd_overlay_fit_unit(const RDOverlayLayout *layouts, int count, float x, float y, float width, float height, float requested)
{
    RDOverlayCircle circles[32];
    float lo = 0, hi = requested;
    if (!layouts || count <= 0 || count > 32 || !isfinite(requested) || requested <= 0) return 0;
    for (int iteration = 0; iteration < 22; ++iteration) {
        float unit = iteration == 0 ? hi : (lo + hi) * 0.5f;
        for (int i = 0; i < count; ++i) circles[i] = rd_overlay_centre(layouts[i], x, y, width, height, unit);
        if (rd_overlay_layout_valid(circles, count)) { lo = unit; if (iteration == 0) return unit; }
        else hi = unit;
    }
    return lo;
}
int rd_overlay_claim(RDOverlayOwner *owner, int64_t finger, int control)
{
    if (owner->active) return 0;
    owner->active = 1; owner->finger = finger; owner->control = control; return 1;
}
int rd_overlay_is_owner(const RDOverlayOwner *owner, int64_t finger)
{
    return owner->active && owner->finger == finger;
}
int rd_overlay_release(RDOverlayOwner *owner, int64_t finger)
{
    if (!rd_overlay_is_owner(owner, finger)) return 0;
    owner->active = 0; owner->control = 0; return 1;
}
void rd_overlay_reset(RDOverlayState *state) { state->running = 0; }
float rd_overlay_walk_scale(int analog_always_run, int running, float walk_speed, float run_speed)
{
    if (!analog_always_run || running || run_speed <= 0.0f) return 1.0f;
    return bound(walk_speed / run_speed, 0.0f, 1.0f);
}
int rd_overlay_surface(float x, float y, int floating, int stick_held, float aim_start)
{
    if (!isfinite(x) || !isfinite(y) || !isfinite(aim_start) || x < 0 || x > 1 || y < 0 || y > 1) return RD_SURFACE_NONE;
    if (floating && !stick_held && x < 0.45f && y > 0.35f) return RD_SURFACE_STICK;
    return x >= bound(aim_start, 0, 1) ? RD_SURFACE_AIM : RD_SURFACE_NONE;
}
RDOverlayMovement rd_overlay_move(RDOverlayState *state, const RDOverlayConfig *c, float x, float y, int modifier)
{
    RDOverlayMovement out = {0};
    float length, live, factor, forward, horizontal, on, off;
    if (!isfinite(x) || !isfinite(y)) { rd_overlay_reset(state); return out; }
    length = sqrtf(x*x + y*y);
    if (length <= bound(c->deadzone, 0.0f, 0.85f) || length <= 0.000001f) { rd_overlay_reset(state); return out; }
    forward = bound(-y, -1.0f, 1.0f);
    on = bound(c->run_on, 0.01f, 1.0f);
    off = bound(c->run_off, 0.0f, on);
    if (!(c->capabilities & RD_OVERLAY_RUN) || forward <= 0.0f) state->running = 0;
    else if (state->running) { if (forward < off) state->running = 0; }
    else if (forward >= on) state->running = 1;
    live = bound((length - bound(c->deadzone, 0.0f, 0.85f)) / (1.0f - bound(c->deadzone, 0.0f, 0.85f)), 0.0f, 1.0f);
    factor = live / length;
    horizontal = x * factor;
    if (c->capabilities & RD_OVERLAY_MOVE) out.forward = bound(-y * factor * c->move_sensitivity, -1.0f, 1.0f);
    if ((c->modern || modifier) && (c->capabilities & RD_OVERLAY_STRAFE)) out.strafe = bound(horizontal * c->move_sensitivity, -1.0f, 1.0f);
    else if (!(c->modern || modifier) && (c->capabilities & RD_OVERLAY_TURN)) out.turn = bound(horizontal * c->turn_sensitivity, -1.0f, 1.0f);
    out.running = state->running;
    return out;
}
