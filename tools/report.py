from copy import deepcopy
from pathlib import Path
from docx import Document
from docx.enum.section import WD_SECTION_START
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.style import WD_STYLE_TYPE
from docx.shared import Cm, Pt, RGBColor
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from PIL import Image, ImageDraw, ImageFont

root = Path(__file__).resolve().parents[1]
assets = root / 'report-assets'
title = '基于Kotlin的AI个人助理与一人公司创业助手应用设计与实现'
members = [('殷欣欣','2024105110142','需求与工作台'),('李晓艺','2024105110130','账户与存储'),('王玲玲','2024105110133','知识库检索'),('马楠博','2024105150102','经营任务与文稿'),('冯瑶','2024105110121','客户语音演练'),('梁梦晓','2024105110124','测试与报告整理')]
doc = Document('E:/browserDownLoad/工学部课程设计报告排版详细规范 - v2026.11.docx')
body = doc._element.body
for node in list(body)[15:]:
    if node.tag != qn('w:sectPr'): body.remove(node)
for node in list(body.sectPr):
    if node.tag in map(qn,['w:headerReference','w:footerReference','w:pgNumType']): body.sectPr.remove(node)

def font(run, size=12, family='宋体', bold=False):
    run.font.name='Times New Roman'; run.font.size=Pt(size); run.bold=bold
    run.font.color.rgb=RGBColor(0,0,0)
    fonts=run._element.get_or_add_rPr().rFonts
    for attr in ['asciiTheme','hAnsiTheme','eastAsiaTheme']: fonts.attrib.pop(qn('w:'+attr),None)
    fonts.set(qn('w:eastAsia'),family)

def cell_text(cell,text):
    para=cell.paragraphs[0]; para.clear();font(para.add_run(text),11)

front,basic,grading=doc.tables[:3]
for row,value in zip(front.rows,['移动应用开发技术','','李华','2026—2027 学年 第 1 学期']): cell_text(row.cells[1],value)
for run in doc.paragraphs[3].runs:
    if not run.text.strip() and run.underline:
        run.text='移动应用开发技术'; run.font.size=Pt(20);break
cell_text(basic.rows[0].cells[1],title)
cell_text(basic.rows[1].cells[1],'题目5，难度系数 h=1.0。以手作工作室接洽海外买手为场景，将个人知识库、经营助理、行动日程和英语客户录音演练整合到 Android 应用。')
cell_text(basic.rows[-1].cells[1],'拟定分工：'+'；'.join(name+'负责'+role for name,_,role in members)+'。')
for tbl,start in [(basic,1),(grading,2)]:
    for _ in range(2): tbl.rows[-1]._tr.addprevious(deepcopy(tbl.rows[6]._tr))
    for row,(name,number,_) in zip(tbl.rows[3:9],members):
        cell_text(row.cells[start],number);cell_text(row.cells[start+1],name)
    for row in tbl.rows:
        for ht in row._tr.xpath('./w:trPr/w:trHeight'):
            ht.set(qn('w:hRule'),'atLeast');ht.set(qn('w:val'),'400')
grading._tbl.remove(grading.rows[-1]._tr)
doc.paragraphs[11].paragraph_format.page_break_before=True
normal=doc.styles['Normal'];normal.font.name='Times New Roman';normal.font.size=Pt(12)
for lvl in [1,2]:
    label=f'Heading {lvl}'
    if label not in doc.styles: doc.styles.add_style(label,WD_STYLE_TYPE.PARAGRAPH)
    style=doc.styles[label];opt=OxmlElement('w:outlineLvl');opt.set(qn('w:val'),str(lvl-1));style.element.get_or_add_pPr().append(opt)

def para(text='',center=False,size=12,family='宋体'):
    item=doc.add_paragraph();fmt=item.paragraph_format;fmt.first_line_indent=Pt(0 if center else 24);fmt.space_before=Pt(0);fmt.space_after=Pt(4);fmt.line_spacing=1.5
    if center:item.alignment=WD_ALIGN_PARAGRAPH.CENTER
    font(item.add_run(text),size,family);return item

def heading(text,lvl=1,new=False):
    item=doc.add_paragraph(style=f'Heading {lvl}');fmt=item.paragraph_format;fmt.first_line_indent=Pt(0);fmt.keep_with_next=True;fmt.page_break_before=new;fmt.space_after=Pt(7);fmt.space_before=Pt(4);fmt.line_spacing=1.2
    font(item.add_run(text),16 if lvl==1 else 14,'黑体');return item

def section(format):
    sec=doc.add_section(WD_SECTION_START.NEW_PAGE);sec.footer.is_linked_to_previous=False
    pg=OxmlElement('w:pgNumType');pg.set(qn('w:fmt'),format);pg.set(qn('w:start'),'1');sec._sectPr.append(pg)
    foot=sec.footer.paragraphs[0];foot.clear();foot.alignment=WD_ALIGN_PARAGRAPH.CENTER;fld=OxmlElement('w:fldSimple');fld.set(qn('w:instr'),'PAGE');foot._p.append(fld)

def figure(file,width,caption):
    item=doc.add_paragraph();item.alignment=WD_ALIGN_PARAGRAPH.CENTER;item.paragraph_format.keep_with_next=True;item.add_run().add_picture(str(file),width=Cm(width));para(caption,True,10.5)

def grid(caption,rows):
    para(caption,True,10.5).paragraph_format.keep_with_next=True
    tbl=doc.add_table(rows=0,cols=len(rows[0]));props=tbl._tbl.tblPr;borders=OxmlElement('w:tblBorders');props.append(borders)
    for side in ['top','bottom','left','right','insideH','insideV']:
        line=OxmlElement('w:'+side);line.set(qn('w:val'),'single');line.set(qn('w:sz'),'4');borders.append(line)
    for index,values in enumerate(rows):
        row=tbl.add_row();row._tr.get_or_add_trPr().append(OxmlElement('w:cantSplit'))
        for cell,value in zip(row.cells,values):
            item=cell.paragraphs[0];item.paragraph_format.space_after=Pt(3);item.paragraph_format.line_spacing=1.15;font(item.add_run(value),10.5,bold=index==0)

def chart(kind):
    img=Image.new('RGB',(1340,510),'white');draw=ImageDraw.Draw(img);face=ImageFont.truetype('C:/Windows/Fonts/simsun.ttc',28)
    def text(x,y,s):draw.multiline_text((x,y),s,font=face,fill='black',anchor='mm',align='center')
    def line(coords):draw.line(coords,fill='black',width=2)
    def actor(x,y,label):
        draw.ellipse((x-14,y-52,x+14,y-24),outline='black',width=2);line((x,y-24,x,y+30));line((x-30,y-5,x+30,y-5));line((x,y+30,x-22,y+64));line((x,y+30,x+22,y+64));text(x,y+94,label)
    if kind=='use':
        draw.rectangle((270,14,1030,494),outline='black',width=2);text(650,45,'一人星球应用');actor(120,230,'创业者');actor(1180,230,'外部模型服务')
        for i,label in enumerate(['管理个人档案与资料','咨询经营问题','生成任务与经营文稿','录制并回听客户答复','上传录音并评测发音']):
            y=110+78*i;line((155,230,430,y));draw.ellipse((430,y-30,900,y+30),outline='black',width=2);text(665,y,label)
            if i in [1,4]:line((900,y,1145,230))
    else:
        draw.rectangle((465,20,875,88),outline='black',width=2);text(670,54,'一人星球');line((670,88,670,140));line((162,140,1167,140))
        for i,(a,b) in enumerate([('工作室','注册登录\n身份与目标\n账户隔离'),('经营助理','会话与模板\n资料检索\n回复与历史'),('行动与文稿','当日任务\n内容生成\n经营日报'),('客户声训','角色提问\n录音与回听\n发音评测')]):
            x=162+335*i;line((x,140,x,190));draw.rectangle((x-141,190,x+141,254),outline='black',width=2);text(x,222,a);line((x,254,x,310));draw.rectangle((x-141,310,x+141,472),outline='black',width=2);text(x,391,b)
    file=assets/(kind+'.png');img.save(file);return file

section('upperRoman');para(title,True,16,'黑体');para('摘  要',True,15,'黑体')
para('独立经营者回复海外买手时，常常需要同时核对报价、安排寄样并组织英语答复。以手作纺织工作室的样品询价为例，本设计将原本分散在便签、聊天记录和录音工具里的操作组织为一个流程：先保存交期和运费条款，再向经营助理求证，将下一步行动加入当日日程，最后跟读并回听给客户的英语答复。')
para('应用采用 Kotlin 开发，使用 Android 原生录音、设备朗读与本地文件存储，界面由随安装包分发的 WebView 页面提供。个人知识库以中英文关键词检索选取相关资料；录音以单声道 PCM 采集，本地对适用句型给出有限的首音观察。需要逐词和音素反馈时，由用户主动上传当前录音至配置的语音评测服务。项目通过调试构建、五项领域单元测试和移动宽度界面检查。真机音质及云端评测效果仍须在配置服务后验证。')
para('关键词：Kotlin；一人公司；检索增强生成；语音评测；移动应用')
doc.add_page_break();para('DESIGN AND IMPLEMENTATION OF A KOTLIN-BASED AI ASSISTANT FOR SOLO ENTREPRENEURS',True,16);para('ABSTRACT',True,14)
para('A solo textile seller must check sample terms, schedule follow-up work and reply to an overseas buyer without a sales team. SoloPilot connects these steps in an Android workspace. The seller records shop policies, asks a business assistant for relevant details and practises an English reply before contacting the buyer. Local accounts keep business records separate. Keyword retrieval selects notes for the assistant, while daily tasks and reusable drafts capture the next action.')
para('The voice module captures mono 16 kHz PCM audio. Learners can listen to a model phrase, record their reply and replay it. A local acoustic heuristic observes the onset of selected words; it does not grade a complete sentence. Optional cloud assessment sends the current recording and reference text only on request. A debug build, five unit tests and mobile-width browser checks were completed. Device recording and live service quality remain to be evaluated with real speakers.')
para('KEY WORDS: Kotlin; solo entrepreneur; retrieval; pronunciation assessment; Android')
doc.add_page_break();para('目  录',True,16,'黑体');toc=doc.add_paragraph();fld=OxmlElement('w:fldSimple');fld.set(qn('w:instr'),'TOC \\o "1-1" \\h \\z \\u');toc._p.append(fld)
section('decimal');heading('1  选题背景与需求分析');heading('1.1  一笔样品订单的三个问题',2)
para('海外买手询问能否先试用样品时，独立设计师要回答三个不同的问题：是否有可承诺的交期、谁承担运费、接下来需要向买手确认什么。只用通用聊天工具，回复往往脱离本店条款；只用任务清单，又无法在通话前练习口头解释。设计以“拿到首个海外样品订单”为经营目标，把资料、行动和练习放在同一个账户下。此场景是设计假设，不代表已开展用户访谈。')
heading('1.2  参与者与验收口径',2);para('经营者维护资料、提问、回访和练习；外部服务只在开启在线对话或主动提交语音后参与。免费工作室每天可发起二十轮咨询，超过额度后仍可访问已有资料与本地练习。模拟付费解除咨询轮次限制，不产生真实扣款。此付费点针对重复咨询频繁的工作室，其实际付费意愿仍需观察。')
figure(chart('use'),15,'图1-1  创业者及外部服务用例图')
heading('2  总体设计与数据组织',new=True);figure(chart('tree'),15,'图2-1  系统功能结构图')
para('本地页面负责显示和采集输入。用户提交操作后，页面携带请求编号、动作和参数交给 Kotlin 控制层；控制层读取当前账户、执行业务校验，异步返回结果。经营请求与录音使用独立执行线程，以避免网络等待阻塞麦克风采样。应用禁止明文网络流量，页面不跳转至外站。')
grid('表2-1  核心数据与保存边界',[('对象','主要数据','使用方式'),('账户','账号、盐、密码派生值、身份、行业、目标','注册与登录；账户决定业务文件'),('会话与资料','会话编号、角色、消息；资料标题、正文','续聊、历史查询和关键词检索'),('任务与文稿','标题、日期、完成状态；类型、正文、收藏','日程跟踪、文稿复用和经营日报'),('语音片段','16 kHz 采样序列、参考句','仅在内存保留最近一次录音，不写入经营档案')])
heading('3  核心算法与实现',new=True);heading('3.1  资料如何进入回答',2)
para('BusinessRules.retrieve 将连续汉字切成相邻双字，将英文拆为长度至少为二的词，统一大小写并去重。每条资料以匹配到的不同词项数量作为分数，剔除零分后取前五条。例如“样品的交期”可召回正文含“样品交期三天”的笔记；“库存”没有命中时返回空集。此算法能解释每次召回，但不能保证同义词匹配，也不能鉴别相互矛盾的政策。')
para('在线模式将最近二十条消息、命中资料和至多八项未完成任务组成请求。配置关闭时，本地规则按任务、文案和复盘等意图响应，并支持对上一问的简单追问。在线调用失败会显示错误，不伪装成本地生成的云端回答。')
heading('3.2  录音与纠音的证据',2);para('AudioRecord 以每秒 16 000 个采样、单声道和 16 位精度读取声音。VoiceLab.wave 按小端序写入 RIFF/WAVE 文件头与 PCM 样本，供本地回放和远端评测复用。录音约四分之一秒以下直接拒绝，单段最长十二秒。')
para('本地每 160 个样本形成一帧。先按均方根幅度跳过弱信号，再统计过零次数，观察起始段是否先有持续的高频摩擦、随后转入低过零率的有声音段。这只是句首 /s/ 的提示：即使检测到摩擦声，也不能断定整句正确；以 /ʃ/ 开头的 Shipping 不适用。噪声和麦克风增益都会影响判断。')
para('逐词评测则提交实际录音及当前参考句，读取服务返回的词准确度、漏读、多读和低分音素。当准确度低于 65 时列出相应音素供复练。此阈值用于呈现建议，不作为能力认证；没有密钥、没有录音或识别失败时均不给出虚构分数。')
heading('4  操作界面与业务流程',new=True);para('在工作台把经营目标拆成当天行动后，进入声训台选择“样品询价”。听客户问句，再对照示范回答 Samples are available on request.。录完先回听，再决定是否上传评测；切换轮次会清除上一句的页面反馈。')
shots=Image.new('RGB',(1190,1200),'white');shots.paste(Image.open(assets/'desk.png'),(0,0));shots.paste(Image.open(assets/'voice.png'),(605,0));shots.save(assets/'screens.png');figure(assets/'screens.png',13.3,'图4-1  工作台与客户对话声训台（移动宽度浏览器预览）')
para('预览使用 APK 中的同一份界面资源，示例数据供浏览；麦克风、设备朗读、账户和持久化操作必须在 Android 中运行。')
heading('5  功能测试与结果',new=True);para('验证分为领域规则、界面行为与真实设备三层。前两层可复现；第三层涉及设备与第三方资源，单独列明，不能用合成信号或页面截图替代。')
grid('表5-1  第一版验证记录',[('检查项','输入或操作','观察结果'),('静音与起音','静音、低频音、高频音接低频音','两项单测通过；仅验证规则分支'),('WAV 编码','单个样本 0x1234','文件总长 46 字节；数据区为 34 12'),('资料和边界','中文命中、无关词、空提问、超长资料','两项单测通过'),('界面导航','390 像素宽打开六个模块、切换报价场景与轮次','六页可见；下一轮显示运费答复，无横向溢出'),('界面降级','浏览器尝试录音、搜索不存在的资料','提示在 Android 中操作；显示无匹配项'),('安装包','Gradle 调试构建与 JVM 测试','生成 APK；五项单元测试通过'),('真机与外部接口','首次授权、拒绝、真人重录、逐词结果、在线续聊','未连接手机或配置凭据，待联调')])
para('真机复验应从同一说话者的两段录音开始：一段正常读 Samples，一段故意漏读一个词。对照两次云端结果和可听见的差异，核查目标词而非只看总分。随后拒绝麦克风权限再试，检查应用能返回原场景。最后切换到第二个账号，核查原账号的笔记和会话不可见。')
heading('6  总结与改进',new=True);para('本设计将商家资料、当日行动和客户沟通组成一条可演示的路径。知识库保留商家的原始交付条款，任务记录下一次回访，声训台帮助使用者在回复买手之前先听、先说、再重录。把文本助理与音频评测分开，避免把“识别出了这个词”误当成“这个词读准了”。')
para('第一版有三个限制。资料检索按字面匹配，无法判断哪条旧报价已失效；每日计划采用固定的目标拆解结构，不会估计真实产能；离线声学观察只适用于指定英文句首。下阶段应先完成真人对照和断网重试测试，再评估同义词召回、条款版本和历史练习对比。若转为多人使用的线上服务，应迁移密钥至服务端，落实访问控制、额度限制与录音保留政策。')
heading('参考文献');para('[1] Android Developers. AudioRecord: Android API Reference. developer.android.com/reference/android/media/AudioRecord.')
para('[2] Microsoft Learn. How to use pronunciation assessment. learn.microsoft.com/azure/ai-services/speech-service/how-to-pronunciation-assessment.')
para('[3] Android Developers. AtomicFile: Android API Reference. developer.android.com/reference/android/util/AtomicFile.')
for sec in doc.sections:
    sec.page_width=Cm(21);sec.page_height=Cm(29.7);sec.top_margin=Cm(2.5);sec.bottom_margin=Cm(2.5);sec.left_margin=Cm(3);sec.right_margin=Cm(2.5)
doc.core_properties.title=title;doc.core_properties.author='、'.join(n for n,_,_ in members);doc.core_properties.comments=''
out=root/'交付';out.mkdir(exist_ok=True);doc.save(out/'SoloPilot课程设计报告.docx')
