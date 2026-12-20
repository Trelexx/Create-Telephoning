from pathlib import Path
import numpy as np
import soundfile as sf
import json
a=Path('src/main/resources/assets/create_telephoning')
(a/'sounds').mkdir(parents=True,exist_ok=True)
(a/'lang').mkdir(parents=True,exist_ok=True)
rate=48000
rng=np.random.default_rng(413)
events={}
def tone(hz,duration,gain=.4,fall=0):
    t=np.arange(int(rate*duration))/rate
    env=np.minimum(1,t*400)*np.minimum(1,(duration-t)*100)
    return gain*env*np.sin(2*np.pi*hz*t)*np.exp(-fall*t)
def knock(hz,k=1):
    y=tone(hz,.105,.48,45)+tone(hz*2.7,.105,.21,75)
    return (y+.15*rng.normal(size=len(y))*np.exp(-np.arange(len(y))/390))*k
def mix(*clips):
    out=np.zeros(max(int(start*rate)+len(y) for start,y in clips))
    for start,y in clips:
        i=int(start*rate);out[i:i+len(y)]+=y
    return out
def repeat(y,count,period):return mix(*[(i*period,y) for i in range(count)])
def emit(key,y):
    name=prefix+'_'+key
    sf.write(a/('sounds/'+name+'.ogg'),np.clip(y,-.96,.96),rate,format='OGG',subtype='VORBIS')
    events[name]={'subtitle':'tel.sound.'+key,'sounds':['create_telephoning:'+name]}
for prefix in ['office','rotary']:
    retro=prefix=='rotary'
    f=310 if retro else 470
    emit('lift',mix((0,knock(f)),(.058,knock(f*1.65,.62))))
    emit('down',mix((0,knock(170 if retro else 200)),(.035,knock(f,.7)),(.085,knock(f,.23))))
    emit('key',mix((0,knock(780,.5)),(.01,tone(697,.08,.2)+tone(1336,.08,.16))))
    emit('dial',mix((0,repeat(knock(1380,.39),6,.028)),(.175,repeat(knock(580,.67),5,.071)),(.505,knock(f))))
    pitch=425 if retro else 440
    emit('tone',tone(pitch,.87,.17)+tone(pitch+6,.87,.07))
    emit('back',tone(pitch,1,.19)+tone(pitch+12,1,.054))
    emit('busy',repeat(tone(pitch,.21,.23),3,.39))
    emit('error',mix(*[(j*.12,tone(pitch*ratio,.12,.25)) for j,ratio in enumerate([1.7,1.3,1,.72])]))
    emit('end',mix((0,tone(pitch,.09,.18)),(.12,tone(pitch*.72,.16,.2)),(.28,knock(f,.52))))
    if retro:
        bell=lambda hz:sum(tone(hz*ratio,.49,vol,decay) for ratio,vol,decay in [(1,.20,9),(1.47,.15,9),(2.19,.12,12),(3.3,.07,17)])
        y=repeat(mix((0,bell(1080)),(.057,bell(1290))),9,.114)
    else:
        y=repeat(repeat(mix((0,tone(880,.056,.23)),(.056,tone(1175,.056,.24))),4,.112),2,.61)
    emit('ring',y)
    emit('connect',mix((0,tone(830,.065,.21)),(.015,tone(1245,.058,.09))))
    for digit in range(10):
        if retro:
            count=digit or 10
            start=(3+.25*count)*.05
            pulse=mix((0,knock(1230,.49)),(.058,knock(620,.29)))
            y=mix((0,repeat(knock(1700,.23),count+1,start/(count+1))),
                  (start,repeat(pulse,count,.10)),(start+.10*count,knock(300,.8)))
            key='pulse'
        else:
            lo,hi=divmod(digit-1,3) if digit else (3,1)
            y=mix((0,knock(710,.28)),(.007,tone([697,770,852,941][lo],.093,.22)+tone([1209,1336,1477][hi],.093,.25)))
            key='dtmf'
        emit(key+str(digit),y)
        events[prefix+'_'+key+str(digit)]['subtitle']='tel.sound.'+key
prefix='rack'
emit('ready',mix((0,tone(1046,.07,.29)),(.083,tone(1568,.11,.24,7))))
emit('beep',tone(1318,.10,.26,9))
emit('warning',repeat(mix((0,tone(880,.13,.32)),(.13,tone(622,.12,.27))),2,.38))
emit('mechanical',mix(*[(i*.055+rng.uniform(0,.01),knock(rng.uniform(275,620),rng.uniform(.45,.88))) for i in range(7)]))
for up in (True,False):
    t=np.arange(int(rate*.6))/rate
    phase=2*np.pi*(88*t+136*t*t if up else 250*t-136*t*t)
    y=np.sin(np.pi*t/.6)*(.17*np.sin(phase)+.055*np.sin(3*phase)+.018*rng.normal(size=len(t)))
    emit('startup' if up else 'shutdown',mix((0,knock(287,.76)),(.029,y),(.055 if up else .52,knock(604,.46))))
(a/'sounds.json').write_text(json.dumps(events,indent=2))
strings="""exchange|Автоматическая телефонная станция|Telephone exchange
switch|Сетевой коммутатор|Network switch
server|Телефонный сервер|Telephone server
gateway|Межстанционный шлюз|Interexchange gateway
terminal|Телекоммуникационный терминал|Telecom terminal
office|Офисный телефон|Office phone
rotary|Дисковый телефон|Rotary phone
idle|Линия свободна|Ready
offline|Нет связи|Network unavailable
conflict|Конфликт АТС|Exchange conflict
dialing|Набор номера|Dialling
outgoing|Вызов абонента|Calling
incoming|Входящий вызов|Incoming call
connected|Разговор|Connected
busy|Занято|Busy
unknown|Номер не существует|No such number
invalid|Проверьте номер|Check number
full|АТС заполнена|Exchange full
taken|Номер занят|Number in use
saved|Сохранено|Saved
ended|Вызов завершён|Call ended
novoice|Голос недоступен • Simple Voice Chat|Voice unavailable • Simple Voice Chat
band.phones|Телефоны|Telephones
band.network|Станция и сеть|Phone network
band.parts|Компоненты|Components
machine|Автоответчик|Answering machine
mail|Почта|Mail
mailCount|Сообщений|Messages
greeting|Приветствие|Greeting
greetRecord|Записать приветствие (10 с)|Record greeting (10 s)
listen|Слушать|Play
delete|Удалить|Delete
sure|Точно?|Confirm?
off|Выкл.|Off
sec| с| s
return|К телефону|Back to phone
noMessages|Новых сообщений пока нет|No messages yet
playing|Воспроизведение|Playing
privatePlay|Сообщение слышите только вы|Only you can hear this audio
offer|Автоответчик|Answering machine
leave|Оставьте сообщение после сигнала (20 с)|Leave a message after the tone (20 s)
recording|Идёт запись|Recording
record|Начать запись|Start recording
talk|Говорите через Simple Voice Chat|Speak using Simple Voice Chat
storeHint|При сохранении звук останется на сервере|Saved audio is stored on the server
draft|Запись остановлена|Recording stopped
draftHelp|Сохранить запись? Осталось|Save this clip? Time left
stop|Стоп|Stop
send|Отправить|Send
saveMail|Сохранить|Save
discard|Отменить|Discard
sent|Доставлено|Delivered
emptyAudio|Нет звука с микрофона|No microphone audio
boxFull|Почта заполнена|Mailbox full
private|Только владелец|Owner only
missed|Пропущено|Missed
answer|Принять|Answer
lift|Снять|Pick up
call|Вызов|Call
hang|Отбой|Hang up
again|Повтор набора|Redial
pause|Пауза после набора|Pause after dialling
history|Журнал|History
code|Код АТС|Area code
links|Связи|Links
host|Сервер|Host
denied|Нужны права владельца АТС или оператора|Exchange owner or operator only
numbers|Номера|Numbers
calls|Вызовы|Calls
log|Журнал|Log
routes|Маршруты|Routes
auto|Авто|Auto
manual|Вручную|Manual
extension|Внутренний|Extension
save|Сохранить|Apply
external|Межстанционные|External calls
switches|Коммутаторы|Switches
guide.exchange|Свяжите АТС с сервером и коммутатором. Владелец станции задаёт код и номера абонентов.|Use data cables to connect a server and switch. The owner manages codes and extensions.
guide.switch|Свяжите АТС и телефоны кабелями данных CEE. Питание поступает от шины стойки или с задних контактов.|Connect phones and exchange with CEE data cables. Use the rack bus or rear power pair.
guide.server|Подключите сервер к АТС кабелем данных. Он хранит таблицу номеров и обрабатывает запросы станции.|Connect to the exchange with a data cable. This module stores and resolves subscriber numbers.
guide.gateway|Соедините две работающие АТС через шлюз. Разрешите межстанционные вызовы с обеих сторон.|Wire two live exchanges through the gateway. Enable external routing at both ends.
guide.terminal|Подайте 120 В и подключите терминал к АТС или её коммутатору. Управлять маршрутами и номерами может владелец АТС.|Supply 120 V and link to the exchange or its switch. The exchange owner can manage numbers and routes.
guide.office|Подключите телефон к коммутатору кабелем данных CEE. Введите цифры и нажмите «Вызов». Оставьте окно открытым во время разговора.|Use a CEE data cable to connect to the switch. Enter digits and press Call. Keep the screen open during the call.
guide.rotary|Подключите к коммутатору. Выбирайте цифры по одной и ждите возврата диска. Пауза после последней цифры запускает вызов.|Connect to the switch. Select a digit and wait for the wheel to return. Pause after the last digit to place the call.
panel|Модуль|Module
op.lookup|Поиск номера|Lookup
op.ring|Вызов|Calling
op.connect|Соединение|Connected
op.stream|Обмен|Transfer
op.release|Отбой|Released
bay|Отсек|Bay
gain|Звук|Volume
ops|Операции|Operations
busload|Мощность шины|Bus demand
direct|Прямое питание|Direct feed
bus|Шина стойки|Rack bus
tripped|Перегрузка|Overload
nosupply|Нет питания|No supply
disable|В ожидание|Standby
enable|Включить|Start
digital|Цифровая АТС|Digital PBX
retro|Релейная АТС|Relay PBX
led0|Выключен|Off
led1|Ожидание|Standby
led2|Работает|Online
led3|Передача|Traffic
led4|Ошибка|Fault
sound.lift|Трубку снимают|Receiver lifted
sound.dtmf|Тональный набор|Touch tone
sound.pulse|Импульсный набор|Rotary pulses
sound.connect|Соединение установлено|Call connected
sound.ready|Модуль готов|Module ready
sound.beep|Сигнал оборудования|Equipment chirps
sound.startup|Модуль запускается|Module starts
sound.shutdown|Модуль выключается|Module shuts down
sound.warning|Сбой оборудования|Equipment fault
sound.mechanical|Шаговые искатели АТС|Exchange selectors click
sound.down|Трубку кладут|Receiver replaced
sound.key|Нажатие клавиши|Key pressed
sound.dial|Диск вращается|Dial turning
sound.tone|Гудок линии|Dial tone
sound.busy|Линия занята|Busy signal
sound.ring|Телефон звонит|Telephone ringing
sound.error|Ошибка соединения|Connection error
sound.end|Отбой|Call ended
sound.back|Длинный гудок|Ringback tone
local.header|Местная телефонная сеть|A local telephone exchange
local.text_1|Вставьте модули в стойку CEE. Подайте питание от шины или сзади. Соедините DATA сервера и АТС.|Insert modules into CEE racks. Use the power bus or rear inputs and link server and exchange via DATA.
local.text_2|Подключите к АТС коммутатор с питанием. Используйте отдельные порты.|Wire a powered switch to the exchange. Use separate ports.
local.text_3|Подключите телефоны к коммутатору. Питание поступает по линии.|Connect each phone to the switch. Phones draw power from the line.
local.text_4|Откройте телефон, наберите внутренний номер и примите вызов на втором аппарате.|Open a phone, dial the other extension and pick up at the far end.
trunk.header|Межстанционная связь|Calling another exchange
trunk.text_1|Назначьте разные коды и подключите сервер к каждой АТС.|Give each exchange a different code and a working server.
trunk.text_2|Соедините АТС через шлюз с питанием.|Connect the two exchanges through a powered gateway.
trunk.text_3|Разрешите маршрут с обеих сторон. Наберите код АТС и номер абонента.|Allow this peer at both ends. Dial its code followed by the extension."""
for j,l in enumerate(['ru_ru','en_us']):
    dictionary={'itemGroup.create_telephoning':'Create: Telephoning'}
    for key,ru,en in [('exchange','Модуль АТС','Telephone Exchange Module'),
                      ('switch','Модуль сетевого коммутатора','Telephone Switch Module'),
                      ('server','Модуль телефонного сервера','Telephone Server Module'),
                      ('gateway','Модуль межстанционного шлюза','Telephone Gateway Module'),
                      ('line_card','Абонентская плата','Line Card'),
                      ('dial_unit','Узел номеронабирателя','Dial Assembly')]:
        dictionary['item.create_telephoning.'+key]=[ru,en][j]
    for i,line in enumerate(strings.splitlines()):
        k,ru,en=line.split('|')
        pre='block.create_telephoning.' if i<7 else 'create_telephoning.ponder.' if k.startswith(('local.','trunk.')) else 'tel.'
        dictionary[pre+k]=[ru,en][j]
    (a/('lang/'+l+'.json')).write_text(json.dumps(dictionary,indent=2,ensure_ascii=False),encoding='utf8')
