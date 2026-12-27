#include "llama.h"
#include <cstdio>
#include <memory>
#include <mutex>
#include <vector>
#include <algorithm>
#include <string>
#include <chrono>
#include <unistd.h>

namespace {
using Clock = std::chrono::steady_clock;
std::mutex guard;
llama_model *model = nullptr;
struct Stats {
    int input=0, output=0, load=0, first=0, total=0, mapped=0;
};
bool mapped=false;
template<typename Emit>
std::string answer(FILE *file, long long offset, const std::string &prompt, bool brief, int threads, Stats &s, Emit emit) {
    std::lock_guard<std::mutex> lock(guard);
    auto start=Clock::now();
    auto ms=[&](){return (int) std::chrono::duration_cast<std::chrono::milliseconds>(Clock::now()-start).count();};
    if(!model){
        llama_log_set([](ggml_log_level,const char*,void*){},nullptr);
        llama_backend_init();
        auto settings=llama_model_default_params();
        settings.n_gpu_layers=0;
        if(!file || offset<0 || fseeko(file,offset,SEEK_SET)!=0)return {};
        mapped=offset%32==0 && llama_supports_mmap();
        settings.load_mode=mapped ? LLAMA_LOAD_MODE_MMAP : LLAMA_LOAD_MODE_NONE;
        model=llama_model_load_from_file_ptr(file,settings);
        if(!model && mapped && fseeko(file,offset,SEEK_SET)==0){
            mapped=false;
            settings.load_mode=LLAMA_LOAD_MODE_NONE;
            model=llama_model_load_from_file_ptr(file,settings);
        }
        if(!model)return {};
    }
    s.mapped=mapped;s.load=ms();
    auto vocab=llama_model_get_vocab(model);
    std::vector<llama_token> toks(1960);
    int n=llama_tokenize(vocab,prompt.data(),prompt.size(),toks.data(),toks.size(),true,true);
    if(n<1 || n>1960)return {};
    s.input=n;
    int limit=brief?32:64;
    auto cfg=llama_context_default_params();
    cfg.n_ctx=std::max(256,((n+limit+255)/256)*256);
    cfg.n_batch=std::min(256,(int)cfg.n_ctx);
    cfg.n_ubatch=128;
    cfg.n_threads=cfg.n_threads_batch=std::clamp(threads,1,4);
    std::unique_ptr<llama_context,decltype(&llama_free)> ctx(llama_init_from_model(model,cfg),llama_free);
    if(!ctx)return {};
    for(int i=0;i<n;i+=256)
        if(llama_decode(ctx.get(),llama_batch_get_one(toks.data()+i,std::min(n-i,256)))!=0)return {};
    std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(llama_sampler_init_greedy(),llama_sampler_free);
    std::string out;
    for(int i=0;i<limit;++i){
        llama_token token=llama_sampler_sample(sampler.get(),ctx.get(),-1);
        if(llama_vocab_is_eog(vocab,token))break;
        char buf[512];
        int len=llama_token_to_piece(vocab,token,buf,sizeof(buf),0,false);
        if(len<=0)break;
        out.append(buf,len);
        if(i==0)s.first=ms();
        s.output++;
        if(i==0 || (i%3)==0)emit(out);
        if(out.size()>(brief?22u:65u) && std::string(".!?").find(out.back())!=std::string::npos)break;
        if(llama_decode(ctx.get(),llama_batch_get_one(&token,1))!=0)break;
    }
    s.total=ms();
    return out;
}
}
#ifdef __ANDROID__
#include <jni.h>
extern "C" JNIEXPORT jbyteArray JNICALL Java_app_stillday_MindService_generate(
    JNIEnv *env,jobject self,jint fd,jlong pos,jbyteArray b,jboolean brief,jint threads,jintArray timings){
    int copy=dup(fd);
    if(copy<0)return nullptr;
    std::unique_ptr<FILE,decltype(&fclose)> file(fdopen(copy,"rb"),fclose);
    if(!file){close(copy);return nullptr;}
    try{
        std::string prompt(env->GetArrayLength(b),' ');
        env->GetByteArrayRegion(b,0,prompt.size(),(jbyte*)prompt.data());
        auto progress=env->GetMethodID(env->GetObjectClass(self),"partial","([B)V");
        if(!progress || env->ExceptionCheck())return nullptr;
        auto bytes=[&](const std::string& value){
            auto a=env->NewByteArray(value.size());
            if(a)env->SetByteArrayRegion(a,0,value.size(),(const jbyte*)value.data());
            return a;
        };
        Stats s;
        auto out=answer(file.get(),pos,prompt,brief,threads,s,[&](const std::string& x){
            auto a=bytes(x);
            if(!a)return;
            env->CallVoidMethod(self,progress,a);
            env->DeleteLocalRef(a);
        });
        const jint v[]={s.input,s.output,s.load,s.first,s.total,s.mapped};
        env->SetIntArrayRegion(timings,0,6,v);
        return bytes(out);
    }catch(...){return nullptr;}
}
#else
#include <iostream>
int main(int argc,char** argv){
    if(argc!=4)return 1;
    std::unique_ptr<FILE,decltype(&fclose)> file(fopen(argv[1],"rb"),fclose);
    std::string p;
    while(std::getline(std::cin,p,'\0')){
        Stats s;
        auto out=answer(file.get(),std::stoll(argv[2]),p,atoi(argv[3]),3,s,[](const auto&){});
        std::cout<<s.input<<" "<<s.output<<" "<<s.load<<" "<<s.first<<" "<<s.total<<" "<<s.mapped<<" "<<out<<"\n"<<std::flush;
    }
    if(model)llama_model_free(model);
    llama_backend_free();
}
#endif
