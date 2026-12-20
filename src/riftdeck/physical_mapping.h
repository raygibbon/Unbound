/* Physical button mapping is independent of the SDL and engine adapters. */
#ifndef RIFTDECK_PHYSICAL_MAPPING_H
#define RIFTDECK_PHYSICAL_MAPPING_H
#include <stddef.h>
/* Sources name physical controls; targets retain the engine's existing key
   bindings. Unmentioned keys pass through, preserving custom/mod bindings. */
static int RiftPhysicalMap(int key,const int *source,const int *target,size_t count)
{
    if(!source || !target || key<=0) return 0;
    for(size_t i=0;i<count;i++) if(source[i] && source[i]==key) return target[i];
    for(size_t i=0;i<count;i++) if(target[i]==key && source[i]!=key) return 0;
    return key;
}
enum { RIFT_PHYSICAL_HELD_MAX=128 };
typedef struct { int instance,source,target; } RiftPhysicalHeld;
typedef struct { RiftPhysicalHeld held[RIFT_PHYSICAL_HELD_MAX]; int count; } RiftPhysicalState;
static int RiftPhysicalPress(RiftPhysicalState *state,int instance,int source,int target)
{
    if(!state || source<=0 || state->count>=RIFT_PHYSICAL_HELD_MAX) return 0;
    for(int i=0;i<state->count;i++) if(state->held[i].instance==instance && state->held[i].source==source) return 0;
    RiftPhysicalHeld h={instance,source,target};state->held[state->count++]=h;return target;
}
static int RiftPhysicalRelease(RiftPhysicalState *state,int instance,int source)
{
    if(!state) return 0;
    for(int i=0;i<state->count;i++) if(state->held[i].instance==instance && state->held[i].source==source) {
        int target=state->held[i].target;state->held[i]=state->held[--state->count];return target;
    }
    return 0;
}
static void RiftPhysicalForget(RiftPhysicalState *state,int instance)
{
    if(!state) return;
    for(int i=state->count-1;i>=0;i--) if(state->held[i].instance==instance) state->held[i]=state->held[--state->count];
}
static int RiftPhysicalTrigger(float value,int held,float press,float release)
{
    if(!(press>=0.05f && press<=0.95f)) press=0.25f;
    if(!(release>=0.f && release<=press)) release=0.18f;
    return held ? value>release : value>=press;
}
static float RiftPhysicalAxis(float value,float deadzone,float sensitivity,int invert)
{
    if(!(value>=-1.f && value<=1.f)) return 0;
    if(!(deadzone>=0.f && deadzone<.9f)) deadzone=0.f;
    if(!(sensitivity>=.25f && sensitivity<=3.f)) sensitivity=1.f;
    float magnitude=value<0 ? -value : value;
    if(magnitude<=deadzone) return 0;
    float result=(magnitude-deadzone)/(1.f-deadzone)*sensitivity;
    if(result>1.f) result=1.f;
    return (value<0 ? -result : result)*(invert?-1.f:1.f);
}
#endif
