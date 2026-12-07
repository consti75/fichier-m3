import os,re,sys
here=os.path.dirname(os.path.abspath(__file__))
src=here
res=os.path.join(here,'..','..','app','src','main','res')
folders={'en':'values','de':'values-de','fr':'values-fr','es':'values-es','it':'values-it','pt':'values-pt','nl':'values-nl',
 'pl':'values-pl','hr':'values-hr','ru':'values-ru','tr':'values-tr','ja':'values-ja','zh-CN':'values-zh-rCN'}
def load(lang):
    d={}
    for line in open(f'{src}/{lang}.txt',encoding='utf-8'):
        line=line.rstrip('\n')
        if not line.strip(): continue
        k,v=line.split('=',1); 
        if k in d: print(lang,'DUP',k)
        d[k]=v
    return d
def esc(v):
    v=v.replace('&','&amp;').replace('<','&lt;').replace('>','&gt;')
    v=v.replace("'","\\'").replace('"','\\"')
    if v[:1] in '@?': v='\\'+v
    return v
ph=lambda v: sorted(re.findall(r'%\d\$[sd]',v))
en=load('en'); ok=True
for lang,folder in folders.items():
    if not os.path.exists(f'{src}/{lang}.txt'): print('skip',lang); continue
    d=load(lang)
    miss=[k for k in en if k not in d]; extra=[k for k in d if k not in en]
    if miss or extra: print(lang,'missing',miss,'extra',extra); ok=False
    for k in d:
        if k in en and ph(d[k])!=ph(en[k]): print(lang,'PLACEHOLDER',k,d[k]); ok=False
    os.makedirs(f'{res}/{folder}',exist_ok=True)
    out=['<?xml version="1.0" encoding="utf-8"?>','<!-- Erzeugt aus tools/i18n/*.txt mit tools/i18n/gen_strings.py: dort ändern, nicht hier. -->','<resources xmlns:tools="http://schemas.android.com/tools" tools:locale="en">' if lang=='en' else '<resources>']
    for k in en:
        if k in d:
            # Der App-Name wird nicht übersetzt: steht nur im Standard (Englisch).
            if k=='app_name' and lang!='en': continue
            attr=' translatable="false"' if k=='app_name' else ''
            out.append(f'    <string name="{k}"{attr}>{esc(d[k])}</string>')
    out.append('</resources>')
    open(f'{res}/{folder}/strings.xml','w',encoding='utf-8').write('\n'.join(out)+'\n')
print('OK' if ok else 'PROBLEMS')
