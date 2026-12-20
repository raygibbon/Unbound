from pathlib import Path

shader = Path('src/common/rendering/gles/gles_shader.cpp').read_text()
post = Path('src/common/rendering/gles/gles_shaderprogram.cpp').read_text()
system = Path('src/common/rendering/gles/gles_system.cpp').read_text()
assert 'SDL_GL_GetProcAddress("glGetProgramBinary")' in shader
assert 'SDL_GL_GetProcAddress("glProgramBinary")' in shader
assert 'SDL_GL_GetProcAddress("glProgramParameteri")' in shader
assert 'SDL_GL_GetProcAddress("glGetProgramBinaryOES")' in shader
assert 'SDL_GL_GetProcAddress("glProgramBinaryOES")' in shader
assert 'IsShaderCacheActive() && binaryHint' in shader
assert 'PrepareGLESProgramBinary(shaderData->hShader)' in shader
assert 'PrepareGLESProgramBinary(mProgram)' in post
assert 'InvalidateCachedProgramBinary(vp_comb, fp_comb)' in shader
assert 'InvalidateCachedProgramBinary(mShaderSources[Vertex], mShaderSources[Fragment])' in post
assert 'm_Extensions.Clear()' in system and 'glGetStringi(GL_EXTENSIONS, i)' in system
print('PASS: GLES binary capability and fallback wiring')
