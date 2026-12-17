'use client';
import {useDesk,Shell,JobRow,Card,titles,type Route} from './ui';
import {Activity,Stats,Conversation} from './Activity';
import {Materials,Review,BatchView} from './Materials';
import {Brief,Sources,Assistant} from './Brief';
import {ProfilePage,Install} from './Profile';
import {Skills,LessonPage} from './Skills';
import {Library,Details,AddJob} from './Library';
export default function Views({route}:{route:Route}){
 const {rows,byId}=useDesk();
 const a=byId.get(route.id||'');
 if(route.page==='library')return <Library route={route}/>;
 if(route.page==='detail'&&a)return <Details a={a}/>;
 if(route.page==='create')return <AddJob/>;
 if(route.page==='materials'&&a)return <Materials a={a} start={route.tab}/>;
 if(route.page==='review')return <Review route={route}/>;
 if(route.page==='batch')return <BatchView route={route}/>;
 if(route.page==='activity')return <Activity route={route}/>;
 if(route.page==='stats')return <Stats/>;
 if(route.page==='inbox'&&a)return <Conversation a={a}/>;
 if(route.page==='skills')return <Skills route={route}/>;
 if(route.page==='lesson')return <LessonPage route={route}/>;
 if(route.page==='profile')return <ProfilePage route={route}/>;
 if(route.page==='install')return <Install/>;
 if(route.page==='brief')return <Brief/>;
 if(route.page==='source')return <Sources/>;
 if(route.page==='assistant')return <Assistant route={route}/>;
 return <Shell title={titles[route.page]}><Card title="未找到此记录">请返回上一级查看当前数据。</Card></Shell>
}
