#include "llama.h"
#include <string>
#include <vector>
#include <memory>
#include <cstdio>
#include <mutex>
#include <algorithm>

namespace {
std::mutex guard;
llama_model * model = nullptr;
std::string answer(const std::string & path,const std::string & prompt,bool classify){
    std::lock_guard<std::mutex> lock(guard);
    if(!model){
        llama_log_set([](ggml_log_level,const char*,void*){},nullptr);
        llama_backend_init();
        auto settings=llama_model_default_params();
        settings.n_gpu_layers=0;
        model=llama_model_load_from_file(path.c_str(),settings);
        if(!model) return {};
    }
    auto vocab=llama_model_get_vocab(model);
    auto cfg=llama_context_default_params();
    cfg.n_ctx=2048; cfg.n_batch=512; cfg.n_ubatch=128;
    cfg.n_threads=3; cfg.n_threads_batch=3;
    std::unique_ptr<llama_context,decltype(&llama_free)> ctx(llama_init_from_model(model,cfg),llama_free);
    if(!ctx)return {};
    std::vector<llama_token> toks(1960);
    int n=llama_tokenize(vocab,prompt.data(),prompt.size(),toks.data(),toks.size(),true,true);
    if(n<1 || n>1960)return {};
    for(int i=0;i<n;i+=512)
        if(llama_decode(ctx.get(),llama_batch_get_one(toks.data()+i,std::min(n-i,512)))!=0)return {};
    auto sampler=llama_sampler_chain_init(llama_sampler_chain_default_params());
    std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> manage(sampler,llama_sampler_free);
    if(classify){
        auto g=llama_sampler_init_grammar(vocab,"root ::= \"A\" | \"B\" | \"C\"","root");
        if(!g)return {};
        llama_sampler_chain_add(sampler,g);
    }
    llama_sampler_chain_add(sampler,llama_sampler_init_greedy());
    std::string out;
    for(int i=0;i<(classify?8:64);++i){
        llama_token token=llama_sampler_sample(sampler,ctx.get(),-1);
        if(llama_vocab_is_eog(vocab,token))break;
        char buf[512];
        int len=llama_token_to_piece(vocab,token,buf,sizeof(buf),0,false);
        if(len<=0)break;
        out.append(buf,len);
        if(classify && !out.empty())break;
        if(!classify && out.size()>64 && out.find_first_of("!?.",60)!=std::string::npos)break;
        if(llama_decode(ctx.get(),llama_batch_get_one(&token,1))!=0)break;
    }
    return out;
}
}
#ifdef __ANDROID__
#include <jni.h>
extern "C" JNIEXPORT jbyteArray JNICALL Java_app_stillday_MindService_generate(JNIEnv * env,jobject,jstring location,jbyteArray b,jboolean classify){
    auto p=env->GetStringUTFChars(location,nullptr);
    if(!p)return nullptr;
    std::string path(p);env->ReleaseStringUTFChars(location,p);
    std::string prompt(env->GetArrayLength(b),' ');
    env->GetByteArrayRegion(b,0,prompt.size(),(jbyte*)prompt.data());
    try{
        auto result=answer(path,prompt,classify);
        auto arr=env->NewByteArray(result.size());
        if(arr)env->SetByteArrayRegion(arr,0,result.size(),(const jbyte*)result.data());
        return arr;
    }catch(...){return nullptr;}
}
#else
#include <iostream>
int main(int argc,char** argv){
    if(argc!=3)return 1;
    std::string p;
    while(std::getline(std::cin,p,'\0'))std::cout<<answer(argv[1],p,argv[2][0]=='1')<<"\n"<<std::flush;
    if(model)llama_model_free(model);
    llama_backend_free();
}
#endif
