// IFactoryTest.aidl
package emdoor.test.factory;
import emdoor.test.factory.IFactoryTestListener;

interface IFactoryTest {
    void handleTestCommand(in byte[] bytes);
    void setFactoryTestResultListener(IFactoryTestListener listener);
}