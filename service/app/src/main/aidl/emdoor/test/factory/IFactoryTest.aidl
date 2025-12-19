// IFactoryTest.aidl
package emdoor.test.factory;
import emdoor.test.factory.IFactoryTestListener;

interface IFactoryTest {
    //异步调用MMI测试接口
    void startMmiTestAsync(int requestId,String key,in Map<String, String> parms);
    //同步调用MMI测试接口
    boolean startMmiTest(int requestId,String key,in Map<String, String> parms);
    //设置回调观察者
    void setFactoryTestResultListener(IFactoryTestListener listener);
}