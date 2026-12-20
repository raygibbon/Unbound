#include "rift_input_ownership.h"
#include "physical_mapping.h"
#include <assert.h>
#include <stdio.h>
int main(void)
{
    { const int target[]={0x1bf,0x1c0,0x1c1}; int source[]={0x1bf,0x1c0,0x1c1};
      assert(RiftPhysicalMap(0x1bf,source,target,3)==0x1bf);
      source[0]=0x1c0;source[1]=0x1bf;
      assert(RiftPhysicalMap(0x1c0,source,target,3)==0x1bf);
      assert(RiftPhysicalMap(0x1bf,source,target,3)==0x1c0);
      source[2]=0;assert(RiftPhysicalMap(0x1c1,source,target,3)==0);
      assert(RiftPhysicalMap(0x1c2,source,target,3)==0x1c2);
      assert(RiftPhysicalMap(1,NULL,target,3)==0);
      assert(!RiftPhysicalTrigger(.24f,0,.25f,.18f));
      assert(RiftPhysicalTrigger(.25f,0,.25f,.18f));
      assert(RiftPhysicalTrigger(.20f,1,.25f,.18f));
      assert(!RiftPhysicalTrigger(.18f,1,.25f,.18f));
      assert(RiftPhysicalAxis(.1f,.2f,1.f,0)==0);
      assert(RiftPhysicalAxis(.6f,.2f,1.f,0)>.49f && RiftPhysicalAxis(.6f,.2f,1.f,0)<.51f);
      assert(RiftPhysicalAxis(1.f,0,2.f,1)==-1.f);
      assert(RiftPhysicalAxis(-1.f,0,1.f,1)==1.f);
      RiftPhysicalState held={0};
      assert(RiftPhysicalPress(&held,4,0x1c0,0x1bf)==0x1bf);
      assert(RiftPhysicalPress(&held,4,0x1c0,0x1bf)==0);
      assert(RiftPhysicalRelease(&held,4,0x1c0)==0x1bf);
      assert(RiftPhysicalRelease(&held,4,0x1c0)==0);
      assert(RiftPhysicalPress(&held,4,0x1c0,0x1bf)==0x1bf);
      held.held[0].target=0; /* context transition releases output but retains source */
      assert(RiftPhysicalPress(&held,4,0x1c0,0x1c0)==0);
      assert(RiftPhysicalRelease(&held,4,0x1c0)==0);
      assert(RiftPhysicalPress(&held,4,0x1c0,0x1c0)==0x1c0);
      RiftPhysicalForget(&held,4);assert(held.count==0);

    }

    RiftInputOwnership state = {0};
    assert(RiftInputUpdate(&state, -1, 10, 1) == 1);
    assert(RiftInputUpdate(&state, 7, 10, 1) == 0);
    assert(RiftInputUpdate(&state, -1, 10, 0) == 0);
    assert(RiftInputUpdate(&state, 7, 10, 0) == -1);
    assert(RiftInputUpdate(&state, 7, 10, 0) == 0);
    assert(RiftInputUpdate(&state, 7, 11, 1) == 1);
    assert(RiftInputUpdate(&state, 8, 11, 1) == 0);
    assert(RiftInputUpdate(&state, 7, 11, 0) == 0);
    assert(RiftInputUpdate(&state, 8, 11, 0) == -1);
    for (int i = 0; i < RIFT_INPUT_CAPACITY; ++i) assert(RiftInputUpdate(&state, i, 100 + i, 1) == 1);
    assert(RiftInputUpdate(&state, 999, 999, 1) == 0);
    for (int i = 0; i < RIFT_INPUT_CAPACITY; ++i) assert(RiftInputUpdate(&state, i, 100 + i, 0) == -1);
    assert(state.count == 0);
    puts("PASS: touch and controller key ownership");
    return 0;
}
